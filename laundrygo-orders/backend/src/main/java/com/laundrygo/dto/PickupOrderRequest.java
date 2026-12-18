package com.laundrygo.dto;

public class PickupOrderRequest {
  private String paymentMethod;
  private Boolean partialLoss;
  private Integer lostWeightKg;

  public String getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

  public Boolean getPartialLoss() { return partialLoss; }
  public void setPartialLoss(Boolean partialLoss) { this.partialLoss = partialLoss; }

  public Integer getLostWeightKg() { return lostWeightKg; }
  public void setLostWeightKg(Integer lostWeightKg) { this.lostWeightKg = lostWeightKg; }
}
