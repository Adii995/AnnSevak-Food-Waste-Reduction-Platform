
package com.AnnSavak.AnnSavak.controller;

import com.AnnSavak.AnnSavak.entity.Complaint;
import com.AnnSavak.AnnSavak.entity.User;
import com.AnnSavak.AnnSavak.repository.ComplaintRepository;
import com.AnnSavak.AnnSavak.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.AnnSavak.AnnSavak.repository.FoodRequestRepository;
import com.AnnSavak.AnnSavak.entity.FoodRequest;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.List;

@Controller
public class ComplaintController {

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final FoodRequestRepository foodRequestRepository;



    public ComplaintController(
            ComplaintRepository complaintRepository,
            UserRepository userRepository,FoodRequestRepository foodRequestRepository) {
        this.complaintRepository = complaintRepository;
        this.userRepository = userRepository;
        this.foodRequestRepository=foodRequestRepository;
    }

    @GetMapping("/complaints/new")
    public String showComplaintForm(
            Model model,
            Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return "redirect:/login";
        }

        User reporter = userRepository.findByEmail(authentication.getName())
                .orElse(null);

        List<User> eligibleUsers = new ArrayList<>();

        if (reporter != null) {

            // NGO: find restaurants with which food requests were made
            List<FoodRequest> requestsByNgo =
                    foodRequestRepository.findByNgoIdOrderByCreatedAtDesc(
                            reporter.getId()
                    );

            for (FoodRequest request : requestsByNgo) {
                if (request.getFood() != null
                        && request.getFood().getRestaurant() != null) {

                    eligibleUsers.add(request.getFood().getRestaurant());
                }
            }

            // Restaurant: find NGOs who requested its food
            List<FoodRequest> requestsForRestaurant =
                    foodRequestRepository.findByFoodRestaurantIdOrderByCreatedAtDesc(
                            reporter.getId()
                    );

            for (FoodRequest request : requestsForRestaurant) {
                if (request.getNgo() != null) {
                    eligibleUsers.add(request.getNgo());
                }
            }

            // Remove duplicates, self, Admin, pending and suspended accounts
            eligibleUsers = eligibleUsers.stream()
                    .filter(user -> !user.getId().equals(reporter.getId()))
                    .filter(user -> !"ADMIN".equalsIgnoreCase(user.getRole()))
                    .filter(user -> "ACTIVE".equalsIgnoreCase(user.getAccountStatus()))
                    .collect(java.util.stream.Collectors.toMap(
                            User::getId,
                            user -> user,
                            (existing, duplicate) -> existing,
                            java.util.LinkedHashMap::new
                    ))
                    .values()
                    .stream()
                    .toList();
        }

        model.addAttribute("complaint", new Complaint());
        model.addAttribute("users", eligibleUsers);

        return "complaint-form";
    }

    @PostMapping("/complaints")
    public String submitComplaint(
            @RequestParam("reportedUserId") Long reportedUserId,
            @RequestParam("complaintReason") String complaintReason,
            @RequestParam("description") String description,
            Authentication authentication,
            RedirectAttributes redirectAttributes) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return "redirect:/login";
        }

        if (complaintReason == null || complaintReason.isBlank()
                || complaintReason.length() > 100
                || description == null || description.isBlank()
                || description.length() > 5000) {
            redirectAttributes.addFlashAttribute(
                    "error", "Please enter a valid reason and description.");
            return "redirect:/complaints/new";
        }

        User reporter = userRepository.findByEmail(authentication.getName())
                .orElse(null);
        User reportedUser = userRepository.findById(reportedUserId)
                .orElse(null);

        boolean hasFoodRequestRelationship = false;

        if (reporter != null && reportedUser != null) {

            // Check whether reporter is an NGO who requested food
            // from the reported restaurant
            boolean ngoRequest = foodRequestRepository
                    .findByNgoIdOrderByCreatedAtDesc(reporter.getId())
                    .stream()
                    .anyMatch(request ->
                            request.getFood() != null
                                    && request.getFood().getRestaurant() != null
                                    && request.getFood().getRestaurant().getId()
                                    .equals(reportedUser.getId())
                    );

            // Check whether reporter is a restaurant whose food
            // was requested by the reported NGO
            boolean restaurantRequest = foodRequestRepository
                    .findByFoodRestaurantIdOrderByCreatedAtDesc(reporter.getId())
                    .stream()
                    .anyMatch(request ->
                            request.getNgo() != null
                                    && request.getNgo().getId().equals(reportedUser.getId())
                    );

            hasFoodRequestRelationship = ngoRequest || restaurantRequest;
        }



        if (reporter == null
                || reportedUser == null
                || reporter.getId().equals(reportedUser.getId())
                || "ADMIN".equalsIgnoreCase(reportedUser.getRole())
                || !"ACTIVE".equalsIgnoreCase(reportedUser.getAccountStatus())
                || !hasFoodRequestRelationship) {

            redirectAttributes.addFlashAttribute(
                    "error", "Please select a valid user to report.");

            return "redirect:/complaints/new";
        }


        Complaint complaint = new Complaint();
        complaint.setReportedUser(reportedUser);
        complaint.setReporter(reporter);
        complaint.setComplaintReason(complaintReason.trim());
        complaint.setDescription(description.trim());

        complaintRepository.save(complaint);

        redirectAttributes.addFlashAttribute(
                "success", "Complaint submitted successfully.");
        return "redirect:/complaints/new";
    }
}
