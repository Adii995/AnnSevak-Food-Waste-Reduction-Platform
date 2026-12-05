package com.AnnSavak.AnnSavak.repository;

import com.AnnSavak.AnnSavak.entity.FoodRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT fr FROM FoodRequest fr WHERE fr.id = :requestId")
    Optional<FoodRequest> findByIdForUpdate(
            @Param("requestId") Long requestId
    );

}