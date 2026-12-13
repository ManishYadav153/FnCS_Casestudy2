package com.fulfilment.application.monolith.fulfilment;

import java.util.List;

/** Persistence port used by {@link AssignFulfilmentUnitUseCase}. */
public interface FulfilmentAssignmentStore {

  List<FulfilmentAssignment> findByStore(Long storeId);

  List<FulfilmentAssignment> findByWarehouse(String warehouseBusinessUnitCode);

  void create(FulfilmentAssignment assignment);
}
