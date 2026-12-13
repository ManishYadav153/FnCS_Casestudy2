package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.List;

/**
 * Manages which warehouses fulfil which products for which stores.
 *
 * <ul>
 *   <li>{@code GET /fulfilment[?storeId=]} lists assignments
 *   <li>{@code POST /fulfilment} creates one: {@code {productId, storeId,
 *       warehouseBusinessUnitCode}}
 *   <li>{@code DELETE /fulfilment/{id}} removes one
 * </ul>
 */
@Path("fulfilment")
@ApplicationScoped
@Produces("application/json")
@Consumes("application/json")
public class FulfilmentResource {

  @Inject FulfilmentAssignmentRepository assignmentRepository;

  @Inject AssignFulfilmentUnitUseCase assignFulfilmentUnitUseCase;

  @Inject ProductRepository productRepository;

  @Inject WarehouseStore warehouseStore;

  @GET
  public List<FulfilmentAssignment> list(@QueryParam("storeId") Long storeId) {
    if (storeId == null) {
      return assignmentRepository.listAll(Sort.by("id"));
    }
    return assignmentRepository.find("storeId", Sort.by("id"), storeId).list();
  }

  @POST
  @Transactional
  public Response create(FulfilmentAssignment request) {
    if (request == null) {
      throw new WebApplicationException("Request body must be provided.", 400);
    }
    if (request.id != null) {
      throw new WebApplicationException("Id was invalidly set on request.", 422);
    }
    if (request.productId == null
        || request.storeId == null
        || request.warehouseBusinessUnitCode == null
        || request.warehouseBusinessUnitCode.isBlank()) {
      throw new WebApplicationException(
          "productId, storeId and warehouseBusinessUnitCode must be provided.", 400);
    }

    if (productRepository.findById(request.productId) == null) {
      throw new WebApplicationException(
          "Product with id of " + request.productId + " does not exist.", 404);
    }
    if (Store.findById(request.storeId) == null) {
      throw new WebApplicationException(
          "Store with id of " + request.storeId + " does not exist.", 404);
    }
    if (warehouseStore.findByBusinessUnitCode(request.warehouseBusinessUnitCode) == null) {
      throw new WebApplicationException(
          "No active warehouse with business unit code "
              + request.warehouseBusinessUnitCode
              + " exists.",
          404);
    }

    FulfilmentAssignment assignment;
    try {
      assignment =
          assignFulfilmentUnitUseCase.assign(
              request.productId, request.storeId, request.warehouseBusinessUnitCode);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new WebApplicationException(e.getMessage(), 400);
    }

    return Response.status(201).entity(assignment).build();
  }

  @DELETE
  @Path("{id}")
  @Transactional
  public Response delete(Long id) {
    if (!assignmentRepository.deleteById(id)) {
      throw new WebApplicationException(
          "Fulfilment assignment with id of " + id + " does not exist.", 404);
    }
    return Response.status(204).build();
  }
}
