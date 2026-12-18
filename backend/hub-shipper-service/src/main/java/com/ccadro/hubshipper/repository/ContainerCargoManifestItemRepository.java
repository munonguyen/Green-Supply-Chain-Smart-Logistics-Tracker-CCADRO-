package com.ccadro.hubshipper.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;

@Repository
public interface ContainerCargoManifestItemRepository extends JpaRepository<ContainerCargoManifestItem, UUID> {
    List<ContainerCargoManifestItem> findByHubCodeOrderByItemCodeAsc(String hubCode);

    Optional<ContainerCargoManifestItem> findByItemCode(String itemCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "select i from ContainerCargoManifestItem i where i.hubCode=:code and i.isDeleted=false and"
                    + " i.itemCode between :start and :end order by i.itemCode")
    List<ContainerCargoManifestItem> findRangeForAssignment(
            @org.springframework.data.repository.query.Param("code") String code,
            @org.springframework.data.repository.query.Param("start") String start,
            @org.springframework.data.repository.query.Param("end") String end);

    List<ContainerCargoManifestItem> findByHubCodeAndAssignedShipperCodeOrderByItemCodeAsc(
            String hubCode, String shipperCode);
}
