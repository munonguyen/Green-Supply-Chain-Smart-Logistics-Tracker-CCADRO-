package com.ccadro.asset.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.ContainerCargoManifestItem;

@Repository
public interface ContainerCargoManifestItemRepository extends JpaRepository<ContainerCargoManifestItem, UUID> {
    @org.springframework.data.jpa.repository.Query(
            "select i.containerCode from ContainerCargoManifestItem i where i.itemCode=:code")
    Optional<String> findContainerCodeByItemCode(@org.springframework.data.repository.query.Param("code") String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select i from ContainerCargoManifestItem i where i.itemCode=:code")
    Optional<ContainerCargoManifestItem> findForUpdate(
            @org.springframework.data.repository.query.Param("code") String code);

    List<ContainerCargoManifestItem> findAllByOrderByItemCodeAsc();

    List<ContainerCargoManifestItem> findByHubCodeOrderByItemCodeAsc(String hubCode);

    List<ContainerCargoManifestItem> findByContainerCodeOrderByItemCodeAsc(String containerCode);

    Optional<ContainerCargoManifestItem> findByItemCode(String itemCode);
}
