package com.AnnSavak.AnnSavak.controller;

import com.AnnSavak.AnnSavak.entity.User;
import com.AnnSavak.AnnSavak.repository.ComplaintRepository;
import com.AnnSavak.AnnSavak.repository.UserRepository;
import com.AnnSavak.AnnSavak.service.AdminTwoFactorService;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.LocalDateTime;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import com.AnnSavak.AnnSavak.service.BrevoEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.AnnSavak.AnnSavak.service.TwoFactorSecretEncryptionService;

@Controller
public class AdminController {

    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final ComplaintRepository complaintRepository;
    private final AdminTwoFactorService twoFactorService;
    private final SessionRegistry sessionRegistry;
    private final BrevoEmailService brevoEmailService;
    private static final int MAX_2FA_FAILED_ATTEMPTS = 6;
    private static final long TWO_FACTOR_LOCKOUT_HOURS = 2;
    private final TwoFactorSecretEncryptionService secretEncryptionService;

    private static final Logger logger =
            LoggerFactory.getLogger(AdminController.class);


    public AdminController(UserRepository userRepository,
                           AdminTwoFactorService twoFactorService,
                           PasswordEncoder passwordEncoder,ComplaintRepository complaintRepository,
                           SessionRegistry sessionRegistry,BrevoEmailService brevoEmailService,
                           TwoFactorSecretEncryptionService secretEncryptionService) {

        this.userRepository = userRepository;
        this.twoFactorService = twoFactorService;
        this.complaintRepository=complaintRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionRegistry = sessionRegistry;
        this.brevoEmailService = brevoEmailService;
        this.secretEncryptionService=secretEncryptionService;
    }

    @GetMapping("/admin/2fa/setup")
    public String setupTwoFactor(Authentication authentication,
                                 Model model) {

        User admin = userRepository
                .findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("Admin not found"));

        if (admin.isTwoFactorEnabled()) {
            return "redirect:/admin/2fa/login";
        }

        String secret = getDecryptedTwoFactorSecret(admin);

        if (secret == null || secret.isBlank()) {
            secret = twoFactorService.generateSecret();

            admin.setTwoFactorSecret(secretEncryptionService.encrypt(secret));
            userRepository.save(admin);
        }

        String qrCode = twoFactorService.generateQrCode(
                admin.getEmail(),
                secret
        );

        model.addAttribute("qrCode", qrCode);
        model.addAttribute("email", admin.getEmail());

        return "admin-2fa-setup";
    }

    @PostMapping("/admin/2fa/verify")
    public String verifyTwoFactor(Authentication authentication,
                                  @RequestParam("code") String code,
                                  HttpSession session) {

        User admin = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("Admin not found"));

        // Check whether admin is temporarily locked
        if (isTwoFactorLocked(admin)) {
            return "redirect:/admin/2fa/setup?locked=true";
        }

        boolean valid = twoFactorService.verifyCode(
                getDecryptedTwoFactorSecret(admin), code
        );

        if (!valid) {
            recordFailedTwoFactorAttempt(admin);

            if (isTwoFactorLocked(admin)) {
                return "redirect:/admin/2fa/setup?locked=true";
            }

            return "redirect:/admin/2fa/setup?error=true";
        }

        resetTwoFactorAttempts(admin);

        admin.setTwoFactorEnabled(true);
        userRepository.save(admin);

        session.setAttribute("ADMIN_2FA_VERIFIED", true);

        return "redirect:/admin/dashboard";
    }

    @GetMapping("/admin/2fa/login")
    public String adminTwoFactorLogin() {
        return "admin-2fa-login";
    }

    @PostMapping("/admin/2fa/login")
    public String verifyAdminLoginCode(Authentication authentication,
                                       @RequestParam("code") String code,
                                       HttpSession session) {

        User admin = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("Admin not found"));

        // Check whether admin is temporarily locked
        if (isTwoFactorLocked(admin)) {
            return "redirect:/admin/2fa/login?locked=true";
        }

        boolean valid = twoFactorService.verifyCode(
                getDecryptedTwoFactorSecret(admin), code
        );

        if (!valid) {
            recordFailedTwoFactorAttempt(admin);

            if (isTwoFactorLocked(admin)) {
                return "redirect:/admin/2fa/login?locked=true";
            }

            return "redirect:/admin/2fa/login?error=true";
        }

        resetTwoFactorAttempts(admin);

        session.setAttribute("ADMIN_2FA_VERIFIED", true);

        return "redirect:/admin/dashboard";
    }
    @GetMapping("/admin/dashboard")
    public String adminDashboard() {
        return "admin-dashboard";
    }
    @GetMapping("/admin/pending")
    public String pendingOrganizations(Model model) {
        model.addAttribute(
                "organizations",
                userRepository.findByStatus("PENDING")
        );
        return "admin-pending";
    }
    @GetMapping("/admin/approved")
    public String approvedOrganizations(Model model) {
        model.addAttribute(
                "organizations",
                userRepository.findByStatus("APPROVED")
        );

        return "admin-approved";
    }

    @PostMapping("/admin/organizations/status")
    public String updateOrganizationStatus(
            @RequestParam("id") Long id,
            @RequestParam("status") String status,
            RedirectAttributes redirectAttributes) {

        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            redirectAttributes.addFlashAttribute("error", "Invalid organization status.");
            return "redirect:/admin/pending";
        }

        User organization = userRepository.findById(id).orElse(null);

        if (organization == null) {
            redirectAttributes.addFlashAttribute("error", "Organization not found.");
            return "redirect:/admin/pending";
        }

        if (!"PENDING".equals(organization.getStatus())) {
            redirectAttributes.addFlashAttribute(
                    "error", "This organization has already been reviewed."
            );
            return "redirect:/admin/pending";
        }

        organization.setStatus(status);

        if ("APPROVED".equals(status)) {
            organization.setAccountStatus("ACTIVE");
        } else {
            organization.setAccountStatus("SUSPENDED");
        }

        userRepository.save(organization);

        // Notify the organization after the status is saved
        sendAccountStatusEmail(organization, status);

        redirectAttributes.addFlashAttribute(
                "success",
                "APPROVED".equals(status)
                        ? "Organization approved successfully."
                        : "Organization rejected successfully."
        );

        return "redirect:/admin/pending";
    }

    @GetMapping("/admin/change-password")
    public String changePasswordPage() {
        return "admin-change-password";
    }

    @PostMapping("/admin/change-password")
    public String changePassword(
            Authentication authentication,
            @RequestParam("currentPassword") String currentPassword,
            @RequestParam("newPassword") String newPassword,
            @RequestParam("confirmPassword") String confirmPassword,
            RedirectAttributes redirectAttributes) {

        User admin = userRepository
                .findByEmail(authentication.getName())
                .orElseThrow(() -> new RuntimeException("Admin not found"));

        if (!passwordEncoder.matches(currentPassword, admin.getPassword())) {
            redirectAttributes.addFlashAttribute(
                    "error", "Current password is incorrect."
            );
            return "redirect:/admin/change-password";
        }

        // Minimum 14 characters
        if (newPassword.length() < 14) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "Password must contain at least 14 characters."
            );
            return "redirect:/admin/change-password";
        }

// BCrypt supports a maximum of 72 UTF-8 bytes
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "Password is too long. Maximum allowed is 72 bytes."
            );
            return "redirect:/admin/change-password";
        }

// Require uppercase, lowercase, digit and special character
        boolean hasUppercase = newPassword.chars()
                .anyMatch(Character::isUpperCase);

        boolean hasLowercase = newPassword.chars()
                .anyMatch(Character::isLowerCase);

        boolean hasDigit = newPassword.chars()
                .anyMatch(Character::isDigit);

        boolean hasSpecialCharacter = newPassword.chars()
                .anyMatch(ch -> !Character.isLetterOrDigit(ch)
                        && !Character.isWhitespace(ch));

        if (!hasUppercase || !hasLowercase
                || !hasDigit || !hasSpecialCharacter) {

            redirectAttributes.addFlashAttribute(
                    "error",
                    "Password must include uppercase, lowercase, number and special character."
            );

            return "redirect:/admin/change-password";
        }
        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute(
                    "error", "New password and confirm password do not match."
            );
            return "redirect:/admin/change-password";
        }

        if (passwordEncoder.matches(newPassword, admin.getPassword())) {
            redirectAttributes.addFlashAttribute(
                    "error", "New password must be different from current password."
            );
            return "redirect:/admin/change-password";
        }

        admin.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(admin);

        expireUserSessions(admin.getEmail());

        redirectAttributes.addFlashAttribute(
                "success",
                "Password changed successfully. Please login again."
        );

        return "redirect:/login?passwordChanged=true";

    }

    @PostMapping("/admin/users/account-status")
    public String updateAccountStatus(
            @RequestParam("id") Long id,
            @RequestParam("accountStatus") String accountStatus,
            RedirectAttributes redirectAttributes) {

        if (!"ACTIVE".equals(accountStatus)
                && !"SUSPENDED".equals(accountStatus)) {
            redirectAttributes.addFlashAttribute("error", "Invalid account status.");
            return "redirect:/admin/complaints";
        }

        User user = userRepository.findById(id).orElse(null);

        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "User not found.");
            return "redirect:/admin/complaints";
        }

        if ("ADMIN".equals(user.getRole())) {
            redirectAttributes.addFlashAttribute(
                    "error", "Admin accounts cannot be suspended here."
            );
            return "redirect:/admin/complaints";
        }

        String previousStatus = user.getAccountStatus();

        user.setAccountStatus(accountStatus);
        userRepository.save(user);

        if ("SUSPENDED".equals(accountStatus)) {
            expireUserSessions(user.getEmail());
        }

        // Send email only when the account status actually changes
        if (!accountStatus.equalsIgnoreCase(
                previousStatus == null ? "" : previousStatus)) {
            sendAccountStatusEmail(user, accountStatus);
        }

        redirectAttributes.addFlashAttribute(
                "success",
                "SUSPENDED".equals(accountStatus)
                        ? "User account suspended successfully."
                        : "User account reactivated successfully."
        );

        return "redirect:/admin/approved";
    }

    @PostMapping("/admin/approved/account-status")
    public String updateApprovedOrganizationAccountStatus(
            @RequestParam("id") Long id,
            @RequestParam("accountStatus") String accountStatus,
            RedirectAttributes redirectAttributes) {

        if (!"ACTIVE".equals(accountStatus)
                && !"SUSPENDED".equals(accountStatus)) {
            redirectAttributes.addFlashAttribute(
                    "error", "Invalid account status."
            );
            return "redirect:/admin/approved";
        }

        User organization = userRepository.findById(id).orElse(null);

        if (organization == null) {
            redirectAttributes.addFlashAttribute(
                    "error", "Organization not found."
            );
            return "redirect:/admin/approved";
        }

        if (!"APPROVED".equals(organization.getStatus())) {
            redirectAttributes.addFlashAttribute(
                    "error", "Only approved organizations can be updated here."
            );
            return "redirect:/admin/approved";
        }

        if ("ADMIN".equals(organization.getRole())) {
            redirectAttributes.addFlashAttribute(
                    "error", "Admin accounts cannot be suspended here."
            );
            return "redirect:/admin/approved";
        }

        String previousStatus = organization.getAccountStatus();

        organization.setAccountStatus(accountStatus);
        userRepository.save(organization);

        if ("SUSPENDED".equals(accountStatus)) {
            expireUserSessions(organization.getEmail());
        }

        // Send email only when account status actually changes
        if (!accountStatus.equalsIgnoreCase(
                previousStatus == null ? "" : previousStatus)) {
            sendAccountStatusEmail(organization, accountStatus);
        }

        redirectAttributes.addFlashAttribute(
                "success",
                "SUSPENDED".equals(accountStatus)
                        ? "Organization account suspended successfully."
                        : "Organization account reactivated successfully."
        );

        return "redirect:/admin/approved";
    }



    private boolean isTwoFactorLocked(User admin) {

        LocalDateTime lockedUntil = admin.getTwoFactorLockedUntil();

        if (lockedUntil == null) {
            return false;
        }

        if (lockedUntil.isAfter(LocalDateTime.now())) {
            return true;
        }

        // Lockout expired: reset previous failed attempts
        admin.setTwoFactorFailedAttempts(0);
        admin.setTwoFactorLockedUntil(null);
        userRepository.save(admin);

        return false;
    }

    private void recordFailedTwoFactorAttempt(User admin) {

        int attempts = admin.getTwoFactorFailedAttempts() + 1;

        admin.setTwoFactorFailedAttempts(attempts);

        if (attempts >= MAX_2FA_FAILED_ATTEMPTS) {

            admin.setTwoFactorLockedUntil(
                    LocalDateTime.now()
                            .plusHours(TWO_FACTOR_LOCKOUT_HOURS)
            );
        }

        userRepository.save(admin);

        // Send email only on the 6th failed attempt
        if (attempts == MAX_2FA_FAILED_ATTEMPTS) {

            try {
                brevoEmailService.sendEmail(
                        admin.getEmail(),
                        "AnnSavak - Admin Security Alert",
                        """
                        <h2>Admin Security Alert</h2>
                        <p>Your admin account has been locked due to 6 failed OTP attempts.</p>
                        <p>OTP verification will be available again after 2 hour.</p>
                        <p>If this wasn't you, please contact the system administrator.</p>
                        """
                );

            } catch (Exception e) {
                logger.error(
                        "Failed to send admin OTP lockout notification to {}",
                        admin.getEmail(),
                        e
                );
            }
        }
    }


    private void resetTwoFactorAttempts(User admin) {

        admin.setTwoFactorFailedAttempts(0);
        admin.setTwoFactorLockedUntil(null);

        userRepository.save(admin);
    }
    private void expireUserSessions(String email) {

        for (Object principal : sessionRegistry.getAllPrincipals()) {

            if (principal instanceof UserDetails userDetails
                    && userDetails.getUsername().equalsIgnoreCase(email)) {

                for (SessionInformation session :
                        sessionRegistry.getAllSessions(principal, false)) {

                    session.expireNow();
                }
            }
        }
    }

    private void sendAccountStatusEmail(User user, String status) {

        String subject;
        String message;

        switch (status) {

            case "APPROVED":
                subject = "Great News! Your AnnSevak Account Is Approved 🌱";
                message = """
        <h2>Wonderful News! You're Officially Part of AnnSevak! 🎉</h2>

        <p>Hello %s,</p>

        <p>We are delighted to inform you that your organization
        has successfully passed the AnnSevak registration review!</p>

        <p><b>Your account has been approved and is now ready to use.</b></p>

        <p>You can now log in to your AnnSevak account and begin
        your journey towards making a meaningful difference.</p>

        <p>By joining AnnSevak, you're helping us ensure that
        surplus food reaches people and communities who need it,
        rather than going to waste.</p>

        <p>We are excited to have you as part of our growing family.
        Together, let's turn surplus food into smiles! 💚</p>

        <br>
        <p>Warm wishes,</p>
        <p><b>Team AnnSevak</b></p>
        """.formatted(getUserDisplayName(user));
                break;



            case "REJECTED":
                subject = "AnnSevak - An Update on Your Registration";

                message = """
        <h2>Your AnnSevak Registration Update</h2>

        <p>Hello %s,</p>

        <p>Thank you for showing interest in becoming a part
        of the AnnSevak family.</p>

        <p>After carefully reviewing your registration details,
        we regret to inform you that your organization could
        not be approved at this time.</p>

        <p>Please don't be discouraged. This does not mean
        that your contribution towards reducing food wastage
        is any less valuable.</p>

        <p>If you believe there has been a misunderstanding,
        or would like further clarification, please feel free
        to contact the AnnSevak team.</p>

        <p>We appreciate your interest and hope to connect
        with you in the future.</p>

        <br>
        <p>With regards,</p>
        <p><b>Team AnnSevak</b></p>
        """.formatted(getUserDisplayName(user));
                break;



            case "ACTIVE":
                subject = "Welcome Back! Your AnnSevak Account Is Active 💚";

                message = """
        <h2>Good News! Your Account Is Active Again! 🎉</h2>

        <p>Hello %s,</p>

        <p>We are happy to let you know that your AnnSevak
        account has been reactivated.</p>

        <p><b>Your account is now ACTIVE, and you can once again
        access your AnnSevak account.</b></p>

        <p>We're glad to have you back as part of our mission
        to reduce food wastage and help communities in need.</p>

        <p>Your participation matters. Let's continue working
        together to make sure that good food reaches those
        who need it. 🌱</p>

        <br>
        <p>Warm regards,</p>
        <p><b>Team AnnSevak</b></p>
        """.formatted(getUserDisplayName(user));
                break;



            case "SUSPENDED":
                subject = "AnnSevak - Important Update About Your Account";

                message = """
        <h2>An Important Update About Your AnnSevak Account</h2>

        <p>Hello %s,</p>

        <p>We would like to inform you that your AnnSevak
        account has temporarily been suspended.</p>

        <p>During this period, you will not be able to log in
        or access the features of your account.</p>

        <p>We understand that this may be inconvenient.
        If you would like to understand the reason for this
        action or need assistance, please contact the
        AnnSevak team.</p>

        <p>We value your participation in our mission and
        appreciate your understanding.</p>

        <p>We hope to resolve any concerns and welcome you
        back to the AnnSevak community.</p>

        <br>
        <p>Regards,</p>
        <p><b>Team AnnSevak</b></p>
        """.formatted(getUserDisplayName(user));
                break;


            default:
                return;
        }

        try {
            brevoEmailService.sendEmail(
                    user.getEmail(),
                    subject,
                    message
            );

            logger.info("Account status notification sent to {}", user.getEmail());

        } catch (Exception e) {
            logger.error(
                    "Failed to send account status notification to {}",
                    user.getEmail(),
                    e
            );
        }
    }

    private String getUserDisplayName(User user) {

        if (user.getBusinessName() != null
                && !user.getBusinessName().isBlank()) {
            return user.getBusinessName();
        }

        if (user.getName() != null && !user.getName().isBlank()) {
            return user.getName();
        }

        return "User";
    }
    @GetMapping("/admin/complaints")
    public String adminComplaints(Model model) {
        model.addAttribute(
                "complaints",
                complaintRepository.findAll(
                        org.springframework.data.domain.Sort
                                .by(org.springframework.data.domain.Sort.Direction.DESC,
                                        "createdAt")
                )
        );
        return "admin-complaints";
    }

    private String getDecryptedTwoFactorSecret(User admin) {

        String storedSecret = admin.getTwoFactorSecret();

        if (storedSecret == null || storedSecret.isBlank()) {
            return storedSecret;
        }

        String decryptedSecret =
                secretEncryptionService.decrypt(storedSecret);

        // Automatically migrate an old plaintext secret.
        if (!secretEncryptionService.isEncrypted(storedSecret)) {

            admin.setTwoFactorSecret(
                    secretEncryptionService.encrypt(decryptedSecret)
            );

            userRepository.save(admin);
        }

        return decryptedSecret;
    }
}