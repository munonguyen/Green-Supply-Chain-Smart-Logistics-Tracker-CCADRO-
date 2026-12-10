package com.ccadro.hubshipper.repository;

import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ContainerCargoManifestItemRepository
    extends JpaRepository<ContainerCargoManifestItem, UUID> {
  List<ContainerCargoManifestItem> findByHubCodeOrderByItemCodeAsc(String hubCode);

  Optional<ContainerCargoManifestItem> findByItemCode(String itemCode);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query(
      "select i from ContainerCargoManifestItem i where i.hubCode=:code order by i.itemCode")
  List<ContainerCargoManifestItem> findHubForAssignment(
      @org.springframework.data.repository.query.Param("code") String code);
}
