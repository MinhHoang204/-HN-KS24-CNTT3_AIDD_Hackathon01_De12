package com.laundrygo.dto;

public class CustomerReportRow {
  private final Long customerId;
  private final String customerName;
  private final int orderCount;
  private final int lateOrderCount;
  private final int totalAmount;

  public CustomerReportRow(
      Long customerId,
      String customerName,
      int orderCount,
      int lateOrderCount,
      int totalAmount) {
    this.customerId = customerId;
    this.customerName = customerName;
    this.orderCount = orderCount;
    this.lateOrderCount = lateOrderCount;
    this.totalAmount = totalAmount;
  }

  public Long getCustomerId() { return customerId; }
  public String getCustomerName() { return customerName; }
  public int getOrderCount() { return orderCount; }
  public int getLateOrderCount() { return lateOrderCount; }
  public int getTotalAmount() { return totalAmount; }
}
