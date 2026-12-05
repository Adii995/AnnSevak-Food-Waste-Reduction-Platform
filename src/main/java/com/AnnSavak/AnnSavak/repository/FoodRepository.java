package com.AnnSavak.AnnSavak.repository;

import com.AnnSavak.AnnSavak.entity.Food;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import java.time.LocalDate;
import java.util.List;

public interface FoodRepository extends JpaRepository<Food, Long> {

    List<Food> findByRestaurantId(Long restaurantId);

    List<Food> findByStatusAndExpiryDateGreaterThanEqualOrderByExpiryDateAsc(
            String status,
            LocalDate date
    );
    List<Food> findByRestaurantIdAndStatus(Long restaurantId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Food f WHERE f.id = :foodId")
    Optional<Food> findByIdForUpdate(@Param("foodId") Long foodId);
}