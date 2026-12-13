package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import com.fulfilment.application.monolith.warehouses.adapters.database.WarehouseRepository;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.usecases.ArchiveWarehouseUseCase;
import com.fulfilment.application.monolith.warehouses.domain.usecases.CreateWarehouseUseCase;
import com.fulfilment.application.monolith.warehouses.domain.usecases.ReplaceWarehouseUseCase;
import com.warehouse.api.WarehouseResource;
import com.warehouse.api.beans.Warehouse;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import org.jboss.resteasy.reactive.ResponseStatus;

import java.util.List;

@RequestScoped
public class WarehouseResourceImpl implements WarehouseResource {

  @Inject private WarehouseRepository warehouseRepository;

  @Inject private CreateWarehouseUseCase createWarehouseUseCase;

  @Inject private ReplaceWarehouseUseCase replaceWarehouseUseCase;

  @Inject private ArchiveWarehouseUseCase archiveWarehouseUseCase;

  @Override
  public List<Warehouse> listAllWarehousesUnits() {
    return warehouseRepository.getAll().stream().map(this::toWarehouseResponse).toList();
  }

  // The JAX-RS annotations are repeated here (instead of only being inherited from the generated
  // interface) so that @ResponseStatus is honoured: the OpenAPI spec requires 201 Created.
  @Override
  @POST
  @Produces("application/json")
  @Consumes("application/json")
  @ResponseStatus(201)
  @Transactional
  public Warehouse createANewWarehouseUnit(@NotNull Warehouse data) {
    var warehouse = toWarehouseEntity(data);
    try {
      createWarehouseUseCase.create(warehouse);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new WebApplicationException(e.getMessage(), 400);
    }

    return toWarehouseResponse(warehouse);
  }

  @Override
  public Warehouse getAWarehouseUnitByID(String id) {
    Long warehouseId;
    try {
      warehouseId = Long.valueOf(id);
    } catch (NumberFormatException e) {
      throw new WebApplicationException("Invalid warehouse id", 400);
    }

    var dbWarehouse = warehouseRepository.findById(warehouseId);

    if (dbWarehouse == null || dbWarehouse.getArchivedAt() != null) {
      throw new WebApplicationException("Warehouse not found", 404);
    }

    return toWarehouseResponse(dbWarehouse.toWarehouse());
  }

  @Override
  @Transactional
  public void archiveAWarehouseUnitByID(String id) {
    Long warehouseId;
    try {
      warehouseId = Long.valueOf(id);
    } catch (NumberFormatException e) {
      throw new WebApplicationException("Invalid warehouse id", 400);
    }

    var dbWarehouse = warehouseRepository.findById(warehouseId);

    if (dbWarehouse == null || dbWarehouse.getArchivedAt() != null) {
      throw new WebApplicationException("Warehouse not found", 404);
    }

    var warehouse = dbWarehouse.toWarehouse();

    try {
      archiveWarehouseUseCase.archive(warehouse);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new WebApplicationException(e.getMessage(), 400);
    }
  }

  @Override
  @Transactional
  public Warehouse replaceTheCurrentActiveWarehouse(
      String businessUnitCode, @NotNull Warehouse data) {
    var newWarehouse = toWarehouseEntity(data);
    newWarehouse.businessUnitCode = businessUnitCode;

    try {
      replaceWarehouseUseCase.replace(newWarehouse);
    } catch (WarehouseNotFoundException e) {
      throw new WebApplicationException(e.getMessage(), 404);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new WebApplicationException(e.getMessage(), 400);
    }

    return toWarehouseResponse(newWarehouse);
  }

  private Warehouse toWarehouseResponse(
      com.fulfilment.application.monolith.warehouses.domain.models.Warehouse warehouse) {
    var response = new Warehouse();
    if (warehouse.id != null) {
      response.setId(String.valueOf(warehouse.id));
    }
    response.setBusinessUnitCode(warehouse.businessUnitCode);
    response.setLocation(warehouse.location);
    response.setCapacity(warehouse.capacity);
    response.setStock(warehouse.stock);

    return response;
  }

  private com.fulfilment.application.monolith.warehouses.domain.models.Warehouse toWarehouseEntity(
          com.warehouse.api.beans.Warehouse wearhouseBean) {
    var warehouse = new com.fulfilment.application.monolith.warehouses.domain.models.Warehouse();
    warehouse.businessUnitCode = wearhouseBean.getBusinessUnitCode();
    warehouse.location = wearhouseBean.getLocation();
    warehouse.capacity = wearhouseBean.getCapacity();
    warehouse.stock = wearhouseBean.getStock();
    return warehouse;
  }
}
