package com.beercompetition.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.beercompetition.pojo.po.EntryPayment;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface EntryPaymentMapper extends BaseMapper<EntryPayment> {

    @Select("""
            SELECT p.*
            FROM entry_payment p
            JOIN beer_entry e ON e.id = p.beer_entry_id
            WHERE e.competition_id = #{competitionId} AND e.brewery_id = #{breweryId}
              AND p.promotion_type = 'FIRST_ENTRY'
              AND (p.paid_time IS NOT NULL OR
                  (e.deleted_flag = 0 AND e.status <> 'CANCELED'
                   AND p.status IN ('UNPAID', 'EXPIRED', 'PENDING_CONFIRM')))
            ORDER BY p.paid_time IS NULL, p.id
            LIMIT 1
            """)
    EntryPayment findFirstEntryClaim(@Param("competitionId") Long competitionId, @Param("breweryId") Long breweryId);
}
