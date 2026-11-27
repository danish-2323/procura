package com.procura.receiving.repo;

import com.procura.receiving.domain.GoodsReceiptItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GoodsReceiptItemRepository extends JpaRepository<GoodsReceiptItem, Long> {
    List<GoodsReceiptItem> findByGoodsReceiptId(Long goodsReceiptId);

    @Query("SELECT gri FROM GoodsReceiptItem gri WHERE gri.poItem.id = :poItemId")
    List<GoodsReceiptItem> findByPoItemId(@Param("poItemId") Long poItemId);
}
