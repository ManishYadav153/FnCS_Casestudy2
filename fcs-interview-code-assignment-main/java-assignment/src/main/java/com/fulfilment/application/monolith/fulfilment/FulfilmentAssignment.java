package com.fulfilment.application.monolith.fulfilment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * States that a {@code Warehouse} is a fulfilment unit of a {@code Product} for a {@code Store}.
 *
 * <p>The warehouse is referenced by its business unit code rather than its technical id, so the
 * assignment carries over automatically when a warehouse is replaced (the replacement re-uses the
 * same business unit code).
 */
@Entity
@Table(
    name = "fulfilment_assignment",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"productId", "storeId", "warehouseBusinessUnitCode"}))
public class FulfilmentAssignment {

  @Id @GeneratedValue public Long id;

  @Column(nullable = false)
  public Long productId;

  @Column(nullable = false)
  public Long storeId;

  @Column(nullable = false)
  public String warehouseBusinessUnitCode;

  public FulfilmentAssignment() {}

  public FulfilmentAssignment(Long productId, Long storeId, String warehouseBusinessUnitCode) {
    this.productId = productId;
    this.storeId = storeId;
    this.warehouseBusinessUnitCode = warehouseBusinessUnitCode;
  }
}
