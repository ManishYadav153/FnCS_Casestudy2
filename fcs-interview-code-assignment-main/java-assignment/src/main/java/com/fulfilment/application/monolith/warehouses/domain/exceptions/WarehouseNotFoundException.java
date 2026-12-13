package com.fulfilment.application.monolith.warehouses.domain.exceptions;

/** Thrown when an operation targets a warehouse that does not exist or is no longer active. */
public class WarehouseNotFoundException extends RuntimeException {

  public WarehouseNotFoundException(String message) {
    super(message);
  }
}
