package com.fulfilment.application.monolith.fulfilment;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;

@ApplicationScoped
public class FulfilmentAssignmentRepository
    implements FulfilmentAssignmentStore, PanacheRepository<FulfilmentAssignment> {

  @Override
  public List<FulfilmentAssignment> findByStore(Long storeId) {
    return find("storeId", storeId).list();
  }

  @Override
  public List<FulfilmentAssignment> findByWarehouse(String warehouseBusinessUnitCode) {
    return find("warehouseBusinessUnitCode", warehouseBusinessUnitCode).list();
  }

  @Override
  public void create(FulfilmentAssignment assignment) {
    persist(assignment);
  }
}
