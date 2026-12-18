package com.laundrygo.controller;

import com.laundrygo.dto.CustomerReportRow;
import com.laundrygo.service.OrderService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final OrderService orderService;

  public ReportController(OrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping("/customers")
  public Map<String, Object> customerReport(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    List<CustomerReportRow> rows = orderService.getCustomerReport(from, to);
    return Map.of("from", from, "to", to, "rows", rows);
  }
}
