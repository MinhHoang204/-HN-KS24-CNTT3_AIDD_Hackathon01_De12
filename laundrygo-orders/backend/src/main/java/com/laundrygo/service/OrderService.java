package com.laundrygo.service;

import com.laundrygo.dto.CreateOrderRequest;
import com.laundrygo.dto.CustomerReportRow;
import com.laundrygo.dto.PickupOrderRequest;
import com.laundrygo.exception.ApiException;
import com.laundrygo.model.Customer;
import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import com.laundrygo.model.PaymentMethod;
import com.laundrygo.model.RescheduleLog;
import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import com.laundrygo.repository.CustomerRepository;
import com.laundrygo.repository.LaundryOrderRepository;
import com.laundrygo.repository.RescheduleLogRepository;
import com.laundrygo.repository.ServiceTypeRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
  public static final int MIN_WEIGHT_KG = 1;
  public static final int MAX_WEIGHT_KG = 20;
  public static final int FREE_PICKUP_DAYS = 2;
  public static final int MAX_RESCHEDULE_COUNT = 2;
  public static final int MAX_MOVED_DAYS = 5;
  public static final int LOW_FEE_DAYS = 1;
  public static final int LOW_DAILY_HOLDING_FEE = 6000;
  public static final int HIGH_DAILY_HOLDING_FEE = 9000;
  public static final int POINTS_VND_STEP = 10000;

  private final LaundryOrderRepository orderRepository;
  private final CustomerRepository customerRepository;
  private final ServiceTypeRepository serviceTypeRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final String configuredToday;

  public OrderService(
      LaundryOrderRepository orderRepository,
      CustomerRepository customerRepository,
      ServiceTypeRepository serviceTypeRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${laundrygo.today:2026-12-22}") String configuredToday) {
    this.orderRepository = orderRepository;
    this.customerRepository = customerRepository;
    this.serviceTypeRepository = serviceTypeRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<ServiceType> listServiceTypes() {
    return serviceTypeRepository.findAllByOrderByIdAsc();
  }

  public List<Customer> listCustomers() {
    return customerRepository.findAllByOrderByIdAsc();
  }

  public List<LaundryOrder> listOrders(String statusFilter, String serviceTypeFilter, String washDateFilter) {
    OrderStatus targetStatus = parseOptionalEnum(
        OrderStatus.class,
        statusFilter,
        "status must be RECEIVED, READY, PICKED_UP or CANCELLED");
    ServiceCode targetServiceCode = parseOptionalEnum(
        ServiceCode.class,
        serviceTypeFilter,
        "serviceType must be WASH_FOLD, DRY_CLEAN or BEDDING");
    LocalDate targetDate = (washDateFilter != null && !washDateFilter.isEmpty())
        ? parseStrictDate(washDateFilter, "washDate")
        : null;

    List<LaundryOrder> orders = orderRepository.findAllByOrderByIdAsc();
    if (targetStatus != null) {
      orders = orders.stream().filter(o -> o.getStatus() == targetStatus).toList();
    }
    if (targetServiceCode != null) {
      orders = orders.stream().filter(o -> o.getServiceType().getCode() == targetServiceCode).toList();
    }
    if (targetDate != null) {
      orders = orders.stream().filter(o -> o.getWashDate().equals(targetDate)).toList();
    }
    return orders;
  }

  private <E extends Enum<E>> E parseOptionalEnum(Class<E> enumType, String rawValue, String errorMessage) {
    if (rawValue == null || rawValue.isEmpty()) {
      return null;
    }
    try {
      return Enum.valueOf(enumType, rawValue);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, errorMessage);
    }
  }

  private LaundryOrder findOrder(Long orderId) {
    return orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  public Map<String, Object> getOrderDetail(Long orderId) {
    LaundryOrder order = findOrder(orderId);
    List<RescheduleLog> history = rescheduleLogRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", order, "history", history);
  }

  /** Holding fee: 6,000 VND for day 1 and 9,000 VND for each additional day. */
  public int calculateHoldingFee(int days) {
    if (days <= 0) {
      return 0;
    }
    return LOW_DAILY_HOLDING_FEE + HIGH_DAILY_HOLDING_FEE * Math.max(0, days - LOW_FEE_DAYS);
  }

  /** Kilograms already booked for one service type on one wash day. CANCELLED orders do not use machines. */
  private int bookedKg(Long serviceTypeId, LocalDate washDate, Long ignoredOrderId) {
    return orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(serviceTypeId, washDate, OrderStatus.CANCELLED)
        .stream()
        .filter(other -> !other.getId().equals(ignoredOrderId))
        .mapToInt(LaundryOrder::getWeightKg)
        .sum();
  }

  private boolean exceedsCapacity(ServiceType serviceType, LocalDate washDate, int weightKg, Long ignoredOrderId) {
    return bookedKg(serviceType.getId(), washDate, ignoredOrderId) + weightKg > serviceType.getDailyCapacityKg();
  }

  public LaundryOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCustomerId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerId is required");
    }
    ServiceCode code;
    try {
      code = ServiceCode.valueOf(String.valueOf(request.getServiceType()));
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "serviceType must be WASH_FOLD, DRY_CLEAN or BEDDING");
    }
    Integer weightKg = request.getWeightKg();
    if (weightKg == null || weightKg < MIN_WEIGHT_KG || weightKg > MAX_WEIGHT_KG) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "weightKg must be a whole number from 1 to 20");
    }
    LocalDate washDate = parseStrictDate(request.getWashDate(), "washDate");
    if (washDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "washDate cannot be in the past");
    }
    Customer customer = customerRepository.findById(request.getCustomerId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
    ServiceType serviceType = serviceTypeRepository.findByCode(code)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service type not found"));
    if (exceedsCapacity(serviceType, washDate, weightKg, -1L)) {
      throw new ApiException(HttpStatus.CONFLICT, "Daily machine capacity of this service is full on that day");
    }

    LaundryOrder order = new LaundryOrder();
    order.setCustomer(customer);
    order.setServiceType(serviceType);
    order.setWeightKg(weightKg);
    order.setWashDate(washDate);
    order.setWashFee(weightKg * serviceType.getPricePerKg());
    order.setStatus(OrderStatus.RECEIVED);
    return orderRepository.save(order);
  }

  public LaundryOrder markReady(Long orderId) {
    LaundryOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.RECEIVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RECEIVED orders can be marked ready");
    }
    LocalDate today = getToday();
    if (order.getWashDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Order cannot be marked ready before its wash date");
    }
    order.setStatus(OrderStatus.READY);
    order.setPickupDeadline(today.plusDays(FREE_PICKUP_DAYS));
    return orderRepository.save(order);
  }

  @Transactional
  public Map<String, Object> rescheduleOrder(Long orderId, String rawNewWashDate) {
    LaundryOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.RECEIVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RECEIVED orders can be rescheduled");
    }
    LocalDate newWashDate = parseStrictDate(rawNewWashDate, "newWashDate");
    LocalDate oldWashDate = order.getWashDate();
    if (!newWashDate.isAfter(oldWashDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newWashDate must be after the current washDate");
    }
    int movedDays = (int) ChronoUnit.DAYS.between(oldWashDate, newWashDate);
    if (movedDays > MAX_MOVED_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One reschedule moves the wash date by at most 5 days");
    }
    LocalDate today = getToday();
    if (!oldWashDate.isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "The wash date is today or has passed; it cannot be moved");
    }
    if (order.getRescheduleCount() >= MAX_RESCHEDULE_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }
    if (exceedsCapacity(order.getServiceType(), newWashDate, order.getWeightKg(), order.getId())) {
      throw new ApiException(HttpStatus.CONFLICT, "Daily machine capacity of this service is full on the new day");
    }

    int fee = calculateHoldingFee(movedDays);
    order.setWashDate(newWashDate);
    order.setRescheduleCount(order.getRescheduleCount() + 1);
    order.setRescheduleFee(order.getRescheduleFee() + fee);
    LaundryOrder saved = orderRepository.save(order);

    RescheduleLog log = new RescheduleLog();
    log.setOrderId(orderId);
    log.setOldWashDate(oldWashDate);
    log.setNewWashDate(newWashDate);
    log.setMovedDays(movedDays);
    log.setFee(fee);
    log.setRescheduledDate(today);
    rescheduleLogRepository.save(log);

    List<RescheduleLog> history = rescheduleLogRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", saved, "fee", fee, "history", history);
  }

  @Transactional
  public Map<String, Object> pickupOrder(Long orderId, PickupOrderRequest request) {
    LaundryOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.READY) {
      throw new ApiException(HttpStatus.CONFLICT, "Only READY orders can be picked up");
    }
    PaymentMethod paymentMethod = parseRequiredPaymentMethod(request);
    boolean isPartialLoss = request != null && Boolean.TRUE.equals(request.getPartialLoss());
    int lostWeightKg = validatePartialLossWeight(order, isPartialLoss, request != null ? request.getLostWeightKg() : null);

    LocalDate today = getToday();
    long lateDays = 0;
    if (order.getPickupDeadline() != null && today.isAfter(order.getPickupDeadline())) {
      lateDays = ChronoUnit.DAYS.between(order.getPickupDeadline(), today);
    }

    int storageFee;
    int compensationAmount = 0;
    int pointsEarned;
    if (isPartialLoss) {
      storageFee = 0;
      int lostWashFee = lostWeightKg * order.getServiceType().getPricePerKg();
      compensationAmount = Math.min(order.getWashFee(), lostWashFee + (lostWashFee / 2));
      int remainingWashFee = order.getWashFee() - lostWashFee;
      pointsEarned = (lateDays == 0) ? (remainingWashFee / POINTS_VND_STEP) : 0;
    } else {
      storageFee = Math.min(calculateHoldingFee((int) lateDays), order.getWashFee());
      pointsEarned = (lateDays == 0) ? (order.getWashFee() / POINTS_VND_STEP) : 0;
    }

    order.setStatus(OrderStatus.PICKED_UP);
    order.setPickedUpDate(today);
    order.setPaymentMethod(paymentMethod);
    order.setStorageFee(storageFee);
    order.setPointsEarned(pointsEarned);
    order.setPartialLoss(isPartialLoss);
    order.setLostWeightKg(lostWeightKg);
    order.setCompensationAmount(compensationAmount);

    Customer customer = order.getCustomer();
    customer.setPoints(customer.getPoints() + pointsEarned);
    customerRepository.save(customer);

    LaundryOrder saved = orderRepository.save(order);
    return Map.of("order", saved, "customerPoints", customer.getPoints());
  }

  private PaymentMethod parseRequiredPaymentMethod(PickupOrderRequest request) {
    String raw = request != null ? request.getPaymentMethod() : null;
    if (raw == null || raw.isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "paymentMethod must be CASH or CARD");
    }
    try {
      return PaymentMethod.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "paymentMethod must be CASH or CARD");
    }
  }

  private int validatePartialLossWeight(LaundryOrder order, boolean isPartialLoss, Integer rawLostWeightKg) {
    if (!isPartialLoss) {
      if (rawLostWeightKg != null && rawLostWeightKg > 0) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "lostWeightKg requires partialLoss=true");
      }
      return 0;
    }
    if (rawLostWeightKg == null || rawLostWeightKg < 1 || rawLostWeightKg >= order.getWeightKg()) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "lostWeightKg must be a whole number from 1 to less than order weightKg");
    }
    return rawLostWeightKg;
  }

  public List<CustomerReportRow> getCustomerReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }

    List<LaundryOrder> pickedOrders = orderRepository.findAllByOrderByIdAsc().stream()
        .filter(o -> o.getStatus() == OrderStatus.PICKED_UP)
        .filter(o -> o.getPickedUpDate() != null
            && !o.getPickedUpDate().isBefore(from)
            && !o.getPickedUpDate().isAfter(to))
        .toList();

    Map<Long, CustomerReportAccumulator> grouped = new TreeMap<>();
    for (LaundryOrder order : pickedOrders) {
      Customer customer = order.getCustomer();
      CustomerReportAccumulator acc = grouped.computeIfAbsent(
          customer.getId(),
          id -> new CustomerReportAccumulator(customer.getId(), customer.getName()));
      boolean isLate = order.getPickupDeadline() != null
          && order.getPickedUpDate().isAfter(order.getPickupDeadline());
      int orderTotal = order.getWashFee()
          + order.getRescheduleFee()
          + order.getStorageFee()
          - order.getCompensationAmount();
      acc.addOrder(isLate, orderTotal);
    }
    return grouped.values().stream().map(CustomerReportAccumulator::toRow).toList();
  }

  private static final class CustomerReportAccumulator {
    private final Long customerId;
    private final String customerName;
    private int orderCount = 0;
    private int lateOrderCount = 0;
    private int totalAmount = 0;

    private CustomerReportAccumulator(Long customerId, String customerName) {
      this.customerId = customerId;
      this.customerName = customerName;
    }

    private void addOrder(boolean isLate, int orderTotal) {
      this.orderCount += 1;
      if (isLate) {
        this.lateOrderCount += 1;
      }
      this.totalAmount += orderTotal;
    }

    private CustomerReportRow toRow() {
      return new CustomerReportRow(customerId, customerName, orderCount, lateOrderCount, totalAmount);
    }
  }
}
