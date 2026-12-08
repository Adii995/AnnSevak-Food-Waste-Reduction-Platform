package com.AnnSavak.AnnSavak.repository;

import com.AnnSavak.AnnSavak.entity.FoodRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;


import java.util.List;

public interface FoodRequestRepository
        extends JpaRepository<FoodRequest, Long> {

    List<FoodRequest> findByFoodRestaurantIdOrderByCreatedAtDesc(
            Long restaurantId
    );

    List<FoodRequest> findByNgoIdOrderByCreatedAtDesc(
            Long ngoId
    );

    boolean existsByFoodIdAndStatus(
            Long foodId,
            String status
    );
    boolean existsByFoodId(Long foodId);

    @Query(
            value = "SELECT * FROM food_requests WHERE id = :requestId FOR UPDATE",
            nativeQuery = true
    )
    Optional<FoodRequest> findByIdForUpdate(
            @Param("requestId") Long requestId
    );

}