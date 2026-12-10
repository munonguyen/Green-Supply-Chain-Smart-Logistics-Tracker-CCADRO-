package com.ccadro.asset.warehouse;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.pagination.PageInput;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class WarehouseController {
  private final WarehouseService service;

  private WarehouseService.Actor actor(HttpServletRequest r) {
    return new WarehouseService.Actor(
        r.getHeader("X-Auth-Username"),
        r.getHeader("X-Auth-Scope"),
        r.getHeader("X-Auth-Customer-Id"),
        r.getHeader("X-Auth-Hub-Code"));
  }

  @GetMapping("/warehouses")
  public Object warehouses(@ModelAttribute PageInput page, HttpServletRequest r) {
    return ApiResponse.success(service.warehouses(actor(r), page));
  }

  @PostMapping("/warehouses")
  public Object register(@Valid @RequestBody WarehouseDtos.Register body, HttpServletRequest r) {
    return ApiResponse.success(service.register(body, actor(r)));
  }

  @GetMapping("/warehouses/{code}/balances")
  public Object balances(
      @PathVariable String code, @ModelAttribute PageInput page, HttpServletRequest r) {
    return ApiResponse.success(service.balances(code, actor(r), page));
  }

  @PostMapping("/warehouses/{code}/receipts")
  public Object receive(
      @PathVariable String code,
      @Valid @RequestBody WarehouseDtos.StockReceipt body,
      HttpServletRequest r) {
    return ApiResponse.success(service.receiveStock(code, body, actor(r)));
  }

  @PostMapping("/warehouses/{code}/releases")
  public Object allocate(
      @PathVariable String code,
      @Valid @RequestBody WarehouseDtos.Release body,
      HttpServletRequest r) {
    return ApiResponse.success(service.allocate(code, body, actor(r)));
  }

  @PostMapping(value = "/warehouses/{code}/external-releases", consumes = "application/json")
  public Object external(
      @PathVariable String code,
      @RequestBody String body,
      @RequestHeader("X-WMS-Signature") String signature,
      HttpServletRequest r) {
    return ApiResponse.success(service.importExternal(code, body, signature, actor(r)));
  }

  @GetMapping("/warehouse-releases")
  public Object releases(@ModelAttribute PageInput page, HttpServletRequest r) {
    return ApiResponse.success(service.releases(actor(r), page));
  }

  @GetMapping("/warehouse-releases/{id}")
  public Object release(@PathVariable UUID id, HttpServletRequest r) {
    return ApiResponse.success(service.release(id, actor(r)));
  }

  @PostMapping("/warehouse-releases/{id}/load")
  public Object load(
      @PathVariable UUID id, @Valid @RequestBody WarehouseDtos.Load body, HttpServletRequest r) {
    return ApiResponse.success(service.load(id, body, actor(r)));
  }

  @PostMapping("/warehouse-releases/{id}/cancel")
  public Object cancel(
      @PathVariable UUID id, @Valid @RequestBody WarehouseDtos.Cancel body, HttpServletRequest r) {
    return ApiResponse.success(service.cancel(id, body, actor(r)));
  }

  @PostMapping("/warehouse-releases/{id}/returns")
  public Object returns(
      @PathVariable UUID id,
      @Valid @RequestBody WarehouseDtos.StockReturn body,
      HttpServletRequest r) {
    return ApiResponse.success(service.returnStock(id, body, actor(r)));
  }

  @PostMapping("/containers/{code}/manifest-receipt")
  public Object manifestReceipt(
      @PathVariable String code,
      @Valid @RequestBody WarehouseDtos.Receipt body,
      HttpServletRequest r) {
    return ApiResponse.success(service.confirmReceipt(code, body, actor(r)));
  }
}
