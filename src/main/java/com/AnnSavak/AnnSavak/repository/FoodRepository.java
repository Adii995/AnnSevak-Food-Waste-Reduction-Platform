package com.AnnSavak.AnnSavak.repository;

import com.AnnSavak.AnnSavak.entity.Food;
import org.springframework.data.jpa.repository.JpaRepository;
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

    @Query(
            value = "SELECT * FROM foods WHERE id = :foodId FOR UPDATE",
            nativeQuery = true
    )
    Optional<Food> findByIdForUpdate(@Param("foodId") Long foodId);
}