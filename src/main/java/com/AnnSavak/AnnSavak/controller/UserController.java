package com.AnnSavak.AnnSavak.controller;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.AnnSavak.AnnSavak.entity.User;
import com.AnnSavak.AnnSavak.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.ui.Model;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
//import java.nio.file.Files;
//import java.nio.file.Path;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionInformation;
//import java.nio.file.Paths;
import java.util.UUID;
import com.AnnSavak.AnnSavak.service.CloudinaryService;
import com.AnnSavak.AnnSavak.security.ForgotPasswordRateLimitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.servlet.http.HttpServletRequest;
import com.AnnSavak.AnnSavak.security.SignupRateLimitService;
import com.AnnSavak.AnnSavak.service.BrevoEmailService;
import org.springframework.beans.factory.annotation.Value;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Iterator;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.util.HexFormat;
import javax.imageio.ImageIO;
@Controller
public class UserController {

    private final ForgotPasswordRateLimitService forgotPasswordRateLimitService;
    private static final Logger logger =
            LoggerFactory.getLogger(UserController.class);
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SignupRateLimitService signupRateLimitService;
    private final BrevoEmailService brevoEmailService;
    private final SessionRegistry sessionRegistry;
    private final CloudinaryService cloudinaryService;

    @Value("${app.base-url}")
    private String appBaseUrl;

    public UserController(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          SignupRateLimitService signupRateLimitService,BrevoEmailService brevoEmailService,
                          ForgotPasswordRateLimitService forgotPasswordRateLimitService,
                          SessionRegistry sessionRegistry,
                          CloudinaryService cloudinaryService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.signupRateLimitService = signupRateLimitService;
        this.brevoEmailService=brevoEmailService;
        this.forgotPasswordRateLimitService=forgotPasswordRateLimitService;
        this.sessionRegistry=sessionRegistry;
        this.cloudinaryService=cloudinaryService;
    }

    private String hashResetToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }
    private void invalidateUserSessions(String email) {

        for (Object principal : sessionRegistry.getAllPrincipals()) {

            if (principal instanceof org.springframework.security.core.userdetails.UserDetails userDetails
                    && userDetails.getUsername().equalsIgnoreCase(email)) {

                for (SessionInformation session :
                        sessionRegistry.getAllSessions(principal, false)) {

                    session.expireNow();
                }
            }
        }
    }

    private boolean isValidPassword(String password) {

        if (password == null || password.isBlank()) {
            return false;
        }

        // Minimum 10 Unicode characters
        int characterCount =
                password.codePointCount(0, password.length());

        if (characterCount < 10) {
            return false;
        }

        // BCrypt supports a maximum of 72 UTF-8 bytes
        int byteLength =
                password.getBytes(StandardCharsets.UTF_8).length;

        return byteLength <= 72;
    }

    @GetMapping("/register")
    public String showRegisterPage(HttpServletRequest request) {

        // Resolve CSRF token before Thymeleaf starts rendering the page
        org.springframework.security.web.csrf.CsrfToken csrfToken =
                (org.springframework.security.web.csrf.CsrfToken)
                        request.getAttribute(
                                org.springframework.security.web.csrf.CsrfToken.class.getName()
                        );

        if (csrfToken != null) {
            csrfToken.getToken();
        }

        return "register";
    }
    @GetMapping("/forgot-password")
    public String forgotPasswordPage() {
        return "forgot-password";
    }
    @PostMapping("/forgot-password")
    public String forgotPassword(
            @RequestParam("email") String email,
            RedirectAttributes redirectAttributes,HttpServletRequest request) {

        String genericMessage =
                "If your email is registered, a password reset link has been sent.";

// Identify requesting IP
        String ipAddress = request.getRemoteAddr();

// Apply IP-based and email-based rate limiting
        if (!forgotPasswordRateLimitService.isAllowed(
                ipAddress, email)) {

            redirectAttributes.addFlashAttribute(
                    "success", genericMessage
            );

            return "redirect:/forgot-password";
        }

// Continue with existing email lookup
        User user = userRepository.findByEmail(email.trim())
                .orElse(null);

        // Unknown email: do not generate a token or send an email
        if (user == null) {
            redirectAttributes.addFlashAttribute("success", genericMessage);
            return "redirect:/forgot-password";
        }

        // Admin accounts cannot use the public password-reset process
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            redirectAttributes.addFlashAttribute("success", genericMessage);
            return "redirect:/forgot-password";
        }

        String resetToken = UUID.randomUUID().toString();

        user.setResetToken(hashResetToken(resetToken));
        user.setResetTokenExpiry(
                java.time.LocalDateTime.now().plusMinutes(15)
        );

        userRepository.save(user);

        String baseUrl = appBaseUrl.replaceAll("/+$", "");

        String resetLink = baseUrl
                + "/reset-password?token=" + resetToken;


        String emailContent = """
    <h2>Let's Get You Back to AnnSevak! 💚</h2>

    <p>Hello %s,</p>

    <p>We received a request to reset the password
    for your AnnSevak account.</p>

    <p>No worries! It happens. You can create a new password
    and get back to being part of our mission.</p>

    <p>Click the button below to reset your password:</p>

    <p style="margin: 25px 0;">
        <a href="%s"
           style="background-color: #15803d;
                  color: #ffffff;
                  padding: 12px 24px;
                  text-decoration: none;
                  border-radius: 8px;
                  font-weight: bold;">
            Reset My Password
        </a>
    </p>

    <p><b>Important:</b> This password reset link will expire
    in 15 minutes.</p>

    <p>If you did not request a password reset,
    please ignore this email. Your password will remain unchanged.</p>

    <p>Your account security matters to us.</p>

    <br>
    <p>Take care,</p>
    <p><b>Team AnnSevak</b></p>
    """.formatted(getUserDisplayName(user), resetLink);


        try {
            brevoEmailService.sendEmail(
                    user.getEmail(),
                    "AnnSevak - Password Reset Request",
                    emailContent
            );
        } catch (Exception e) {

            // If email delivery fails, invalidate the generated token
            user.setResetToken(null);
            user.setResetTokenExpiry(null);
            userRepository.save(user);
        }

        redirectAttributes.addFlashAttribute("success", genericMessage);

        return "redirect:/forgot-password";
    }
    @GetMapping("/reset-password")
    public String resetPasswordPage(
            @RequestParam("token") String token,
            Model model) {

        User user = userRepository.findByResetToken(hashResetToken(token))
                .orElse(null);


        if (user == null ||
                "ADMIN".equalsIgnoreCase(user.getRole()) ||
                user.getResetTokenExpiry() == null ||
                user.getResetTokenExpiry().isBefore(java.time.LocalDateTime.now())) {

            return "redirect:/forgot-password?error=invalid";
        }


        model.addAttribute("token", token);

        return "reset-password";
    }
    @PostMapping("/reset-password")
    public String resetPassword(
            @RequestParam("token") String token,
            @RequestParam("password") String password,
            @RequestParam("confirmPassword") String confirmPassword,
            RedirectAttributes redirectAttributes) {


        User user = userRepository.findByResetToken(hashResetToken(token))
                .orElse(null);



        if (user == null ||
                "ADMIN".equalsIgnoreCase(user.getRole()) ||
                user.getResetTokenExpiry() == null ||
                user.getResetTokenExpiry().isBefore(java.time.LocalDateTime.now())) {

            redirectAttributes.addFlashAttribute(
                    "error",
                    "This password reset link is invalid or expired."
            );

            return "redirect:/forgot-password";
        }


        if (!password.equals(confirmPassword)) {

            redirectAttributes.addFlashAttribute(
                    "error",
                    "Passwords do not match."
            );

            return "redirect:/reset-password?token=" + token;
        }

        if (!isValidPassword(password)) {

            redirectAttributes.addFlashAttribute(
                    "error",
                    "Password must be at least 10 characters and within the allowed length."
            );

            return "redirect:/reset-password?token=" + token;
        }

        user.setPassword(passwordEncoder.encode(password));

        user.setResetToken(null);
        user.setResetTokenExpiry(null);

        userRepository.save(user);
        invalidateUserSessions(user.getEmail());



        redirectAttributes.addFlashAttribute(
                "success",
                "Password reset successfully. You can now login."
        );

        return "redirect:/login?resetSuccess=true";
    }



    @PostMapping("/register")
    public String registerUser(
            @RequestParam("role") String role,

            @RequestParam(value = "restaurantName", required = false) String restaurantName,
            @RequestParam(value = "restaurantOwner", required = false) String restaurantOwner,
            @RequestParam(value = "restaurantAddress", required = false) String restaurantAddress,
            @RequestParam(value = "restaurantLocation", required = false) String restaurantLocation,
            @RequestParam(value = "restaurantFssai", required = false) String restaurantFssai,
            @RequestParam(value = "restaurantGstin", required = false) String restaurantGstin,
            @RequestParam(value = "restaurantMobile", required = false) String restaurantMobile,
            @RequestParam(value = "restaurantEmail", required = false) String restaurantEmail,
            @RequestParam(value = "restaurantPassword", required = false) String restaurantPassword,

            @RequestParam(value = "hotelName", required = false) String hotelName,
            @RequestParam(value = "hotelOwner", required = false) String hotelOwner,
            @RequestParam(value = "hotelAddress", required = false) String hotelAddress,
            @RequestParam(value = "hotelLocation", required = false) String hotelLocation,
            @RequestParam(value = "hotelFssai", required = false) String hotelFssai,
            @RequestParam(value = "hotelGstin", required = false) String hotelGstin,
            @RequestParam(value = "hotelMobile", required = false) String hotelMobile,
            @RequestParam(value = "hotelEmail", required = false) String hotelEmail,
            @RequestParam(value = "hotelPassword", required = false) String hotelPassword,

            @RequestParam(value = "banquetName", required = false) String banquetName,
            @RequestParam(value = "banquetOwner", required = false) String banquetOwner,
            @RequestParam(value = "banquetAddress", required = false) String banquetAddress,
            @RequestParam(value = "banquetLocation", required = false) String banquetLocation,
            @RequestParam(value = "banquetMobile", required = false) String banquetMobile,
            @RequestParam(value = "banquetEmail", required = false) String banquetEmail,
            @RequestParam(value = "banquetPassword", required = false) String banquetPassword,

            @RequestParam(value = "cateringName", required = false) String cateringName,
            @RequestParam(value = "cateringOwner", required = false) String cateringOwner,
            @RequestParam(value = "cateringAddress", required = false) String cateringAddress,
            @RequestParam(value = "cateringLocation", required = false) String cateringLocation,
            @RequestParam(value = "cateringFssai", required = false) String cateringFssai,
            @RequestParam(value = "cateringGstin", required = false) String cateringGstin,
            @RequestParam(value = "cateringMobile", required = false) String cateringMobile,
            @RequestParam(value = "cateringEmail", required = false) String cateringEmail,
            @RequestParam(value = "cateringPassword", required = false) String cateringPassword,

            @RequestParam(value = "hospitalName", required = false) String hospitalName,
            @RequestParam(value = "hospitalAuthority", required = false) String hospitalAuthority,
            @RequestParam(value = "hospitalAddress", required = false) String hospitalAddress,
            @RequestParam(value = "hospitalLocation", required = false) String hospitalLocation,
            @RequestParam(value = "hospitalMobile", required = false) String hospitalMobile,
            @RequestParam(value = "hospitalEmail", required = false) String hospitalEmail,
            @RequestParam(value = "hospitalPassword", required = false) String hospitalPassword,

            @RequestParam(value = "eventName", required = false) String eventName,
            @RequestParam(value = "eventAuthority", required = false) String eventAuthority,
            @RequestParam(value = "eventAddress", required = false) String eventAddress,
            @RequestParam(value = "eventLocation", required = false) String eventLocation,
            @RequestParam(value = "eventMobile", required = false) String eventMobile,
            @RequestParam(value = "eventEmail", required = false) String eventEmail,
            @RequestParam(value = "eventPassword", required = false) String eventPassword,

            @RequestParam(value = "ngoName", required = false) String ngoName,
            @RequestParam(value = "ngoAddress", required = false) String ngoAddress,
            @RequestParam(value = "ngoMobile", required = false) String ngoMobile,
            @RequestParam(value = "ngoEmail", required = false) String ngoEmail,
            @RequestParam(value = "ngoPassword", required = false) String ngoPassword,

            @RequestParam(value = "oldAgeHomeName", required = false) String oldAgeHomeName,
            @RequestParam(value = "oldAgeHomeAddress", required = false) String oldAgeHomeAddress,
            @RequestParam(value = "oldAgeHomeMobile", required = false) String oldAgeHomeMobile,
            @RequestParam(value = "oldAgeHomeEmail", required = false) String oldAgeHomeEmail,
            @RequestParam(value = "oldAgeHomePassword", required = false) String oldAgeHomePassword,

            @RequestParam(value = "childCareName", required = false) String childCareName,
            @RequestParam(value = "childCareAddress", required = false) String childCareAddress,
            @RequestParam(value = "childCareMobile", required = false) String childCareMobile,
            @RequestParam(value = "childCareEmail", required = false) String childCareEmail,
            @RequestParam(value = "childCarePassword", required = false) String childCarePassword,

            @RequestParam(value = "shelterName", required = false) String shelterName,
            @RequestParam(value = "shelterAddress", required = false) String shelterAddress,
            @RequestParam(value = "shelterMobile", required = false) String shelterMobile,
            @RequestParam(value = "shelterEmail", required = false) String shelterEmail,
            @RequestParam(value = "shelterPassword", required = false) String shelterPassword,

            @RequestParam(value = "compostingName", required = false) String compostingName,
            @RequestParam(value = "compostingAddress", required = false) String compostingAddress,
            @RequestParam(value = "compostingMobile", required = false) String compostingMobile,
            @RequestParam(value = "compostingEmail", required = false) String compostingEmail,
            @RequestParam(value = "compostingPassword", required = false) String compostingPassword,

            @RequestParam(value = "wasteName", required = false) String wasteName,
            @RequestParam(value = "wasteAddress", required = false) String wasteAddress,
            @RequestParam(value = "wasteMobile", required = false) String wasteMobile,
            @RequestParam(value = "wasteEmail", required = false) String wasteEmail,
            @RequestParam(value = "wastePassword", required = false) String wastePassword,

            @RequestParam(value = "gaushalaName", required = false) String gaushalaName,
            @RequestParam(value = "gaushalaResponsible", required = false) String gaushalaResponsible,
            @RequestParam(value = "gaushalaAddress", required = false) String gaushalaAddress,
            @RequestParam(value = "gaushalaLocation", required = false) String gaushalaLocation,
            @RequestParam(value = "gaushalaMobile", required = false) String gaushalaMobile,
            @RequestParam(value = "gaushalaEmail", required = false) String gaushalaEmail,
            @RequestParam(value = "gaushalaPassword", required = false) String gaushalaPassword,

            @RequestParam(value = "banquetOwnerPhoto", required = false) MultipartFile banquetOwnerPhoto,

            @RequestParam(value = "eventAuthorityPhoto", required = false) MultipartFile eventAuthorityPhoto,

            @RequestParam(value = "latitude", required = false) Double latitude,
            @RequestParam(value = "longitude", required = false) Double longitude,
            HttpServletRequest request
    ) throws IOException {

        String ipAddress = request.getRemoteAddr();

        if (signupRateLimitService.isBlocked(ipAddress)) {
            return "redirect:/register?error=rateLimit";
        }

        if (signupRateLimitService.recordAttempt(ipAddress)) {
            return "redirect:/register?error=rateLimit";
        }
        // Get the raw password according to selected registration role
        String rawPassword = switch (role) {

            case "RESTAURANT" -> restaurantPassword;
            case "HOTEL" -> hotelPassword;
            case "BANQUET_HALL" -> banquetPassword;
            case "CATERING" -> cateringPassword;
            case "HOSPITAL" -> hospitalPassword;
            case "EVENT_ORGANIZER" -> eventPassword;
            case "NGO" -> ngoPassword;
            case "OLD_AGE_HOME" -> oldAgeHomePassword;
            case "CHILD_CARE_HOME" -> childCarePassword;
            case "SHELTER_HOME" -> shelterPassword;
            case "COMPOSTING_PARTNER" -> compostingPassword;
            case "WASTE_MANAGEMENT_PARTNER" -> wastePassword;
            case "GAUSHALA" -> gaushalaPassword;

            default -> null;
        };

// Validate password before BCrypt encoding
        if (!isValidPassword(rawPassword)) {
            return "redirect:/register?error=invalidPassword";
        }


        if (latitude == null || longitude == null ||
                !Double.isFinite(latitude) || !Double.isFinite(longitude) ||
                latitude < -90 || latitude > 90 ||
                longitude < -180 || longitude > 180) {
            return "redirect:/register?locationRequired=true";
        }


        User user = new User();

        user.setRole(role);
        user.setStatus("PENDING");
        user.setAccountStatus("PENDING");

        switch (role) {

            case "RESTAURANT":
                user.setAccountType("DONOR");
                user.setCategory("RESTAURANT");
                user.setBusinessName(restaurantName);
                user.setOwnerName(restaurantOwner);
                user.setAddress(restaurantAddress);
                user.setLocation(restaurantLocation);
                user.setFssai(restaurantFssai);
                user.setGstin(restaurantGstin);
                user.setMobile(restaurantMobile);
                user.setEmail(restaurantEmail);
                user.setPassword(passwordEncoder.encode(restaurantPassword));
                break;

            case "HOTEL":
                user.setAccountType("DONOR");
                user.setCategory("HOTEL");
                user.setBusinessName(hotelName);
                user.setOwnerName(hotelOwner);
                user.setAddress(hotelAddress);
                user.setLocation(hotelLocation);
                user.setFssai(hotelFssai);
                user.setGstin(hotelGstin);
                user.setMobile(hotelMobile);
                user.setEmail(hotelEmail);
                user.setPassword(passwordEncoder.encode(hotelPassword));
                break;

            case "BANQUET_HALL":
                user.setAccountType("DONOR");
                user.setCategory("BANQUET_HALL");
                user.setBusinessName(banquetName);
                user.setOwnerName(banquetOwner);
                user.setAddress(banquetAddress);
                user.setLocation(banquetLocation);
                user.setMobile(banquetMobile);
                user.setEmail(banquetEmail);
                user.setPassword(passwordEncoder.encode(banquetPassword));
                break;

            case "CATERING":
                user.setAccountType("DONOR");
                user.setCategory("CATERING");
                user.setBusinessName(cateringName);
                user.setOwnerName(cateringOwner);
                user.setAddress(cateringAddress);
                user.setLocation(cateringLocation);
                user.setFssai(cateringFssai);
                user.setGstin(cateringGstin);
                user.setMobile(cateringMobile);
                user.setEmail(cateringEmail);
                user.setPassword(passwordEncoder.encode(cateringPassword));
                break;

            case "HOSPITAL":
                user.setAccountType("DONOR");
                user.setCategory("HOSPITAL");
                user.setBusinessName(hospitalName);
                user.setOwnerName(hospitalAuthority);
                user.setAddress(hospitalAddress);
                user.setLocation(hospitalLocation);
                user.setMobile(hospitalMobile);
                user.setEmail(hospitalEmail);
                user.setPassword(passwordEncoder.encode(hospitalPassword));
                break;

            case "EVENT_ORGANIZER":
                user.setAccountType("DONOR");
                user.setCategory("EVENT_ORGANIZER");
                user.setBusinessName(eventName);
                user.setOwnerName(eventAuthority);
                user.setAddress(eventAddress);
                user.setLocation(eventLocation);
                user.setMobile(eventMobile);
                user.setEmail(eventEmail);
                user.setPassword(passwordEncoder.encode(eventPassword));
                break;

            case "NGO":
                user.setAccountType("RECIPIENT");
                user.setCategory("NGO");
                user.setBusinessName(ngoName);
                user.setAddress(ngoAddress);
                user.setMobile(ngoMobile);
                user.setEmail(ngoEmail);
                user.setPassword(passwordEncoder.encode(ngoPassword));
                break;

            case "OLD_AGE_HOME":
                user.setAccountType("RECIPIENT");
                user.setCategory("OLD_AGE_HOME");
                user.setBusinessName(oldAgeHomeName);
                user.setAddress(oldAgeHomeAddress);
                user.setMobile(oldAgeHomeMobile);
                user.setEmail(oldAgeHomeEmail);
                user.setPassword(passwordEncoder.encode(oldAgeHomePassword));
                break;

            case "CHILD_CARE_HOME":
                user.setAccountType("RECIPIENT");
                user.setCategory("CHILD_CARE_HOME");
                user.setBusinessName(childCareName);
                user.setAddress(childCareAddress);
                user.setMobile(childCareMobile);
                user.setEmail(childCareEmail);
                user.setPassword(passwordEncoder.encode(childCarePassword));
                break;

            case "SHELTER_HOME":
                user.setAccountType("RECIPIENT");
                user.setCategory("SHELTER_HOME");
                user.setBusinessName(shelterName);
                user.setAddress(shelterAddress);
                user.setMobile(shelterMobile);
                user.setEmail(shelterEmail);
                user.setPassword(passwordEncoder.encode(shelterPassword));
                break;

            case "COMPOSTING_PARTNER":
                user.setAccountType("RECIPIENT");
                user.setCategory("COMPOSTING_PARTNER");
                user.setBusinessName(compostingName);
                user.setAddress(compostingAddress);
                user.setMobile(compostingMobile);
                user.setEmail(compostingEmail);
                user.setPassword(passwordEncoder.encode(compostingPassword));
                break;

            case "WASTE_MANAGEMENT_PARTNER":
                user.setAccountType("RECIPIENT");
                user.setCategory("WASTE_MANAGEMENT_PARTNER");
                user.setBusinessName(wasteName);
                user.setAddress(wasteAddress);
                user.setMobile(wasteMobile);
                user.setEmail(wasteEmail);
                user.setPassword(passwordEncoder.encode(wastePassword));
                break;

            case "GAUSHALA":
                user.setAccountType("RECIPIENT");
                user.setCategory("GAUSHALA");
                user.setBusinessName(gaushalaName);
                user.setOwnerName(gaushalaResponsible);
                user.setAddress(gaushalaAddress);
                user.setLocation(gaushalaLocation);
                user.setMobile(gaushalaMobile);
                user.setEmail(gaushalaEmail);
                user.setPassword(passwordEncoder.encode(gaushalaPassword));
                break;

            default:
                return "redirect:/register";
        }
        // Normalize email and mobile before checking duplicates
        String normalizedEmail = user.getEmail() == null
                ? ""
                : user.getEmail().trim().toLowerCase();

        String normalizedMobile = user.getMobile() == null
                ? ""
                : user.getMobile().trim();

        user.setEmail(normalizedEmail);
        user.setMobile(normalizedMobile);

// Check duplicate email
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return "redirect:/register?error=emailExists";
        }

// Check duplicate mobile
        if (!normalizedMobile.isEmpty() &&
                userRepository.existsByMobile(normalizedMobile)) {
            return "redirect:/register?error=mobileExists";
        }

        if ("BANQUET_HALL".equals(role)) {
            savePhoto(user, banquetOwnerPhoto);
        }

        if ("EVENT_ORGANIZER".equals(role)) {
            savePhoto(user, eventAuthorityPhoto);
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return "redirect:/register?error=emailExists";
        }

        if (userRepository.existsByMobile(normalizedMobile)) {
            return "redirect:/register?error=mobileExists";
        }

        user.setLatitude(latitude);
        user.setLongitude(longitude);

        user.setName(user.getBusinessName());

// Save user in database first
        userRepository.save(user);

// Send welcome email after successful registration

        String emailContent = """
    <h2>Welcome to AnnSevak! 🌱</h2>

    <p>Hello %s,</p>

    <p>We're delighted to welcome you to the AnnSevak family!</p>

    <p>Thank you for taking the initiative to become part of our
    mission to reduce food wastage and help communities in need.</p>

    <h3>Your registration has been received successfully!</h3>

    <p>Our team is currently reviewing your registration.
    Your account is pending admin approval.</p>

    <p>Once your account is reviewed, we'll notify you by email
    about the next steps.</p>

    <p>Every small effort makes a big difference. Together,
    we can ensure that good food reaches people who need it
    instead of going to waste. 💚</p>

    <p>Thank you for being a part of this meaningful journey!</p>

    <br>
    <p>With gratitude,</p>
    <p><b>Team AnnSevak</b></p>
    """.formatted(getUserDisplayName(user));


        try {
            brevoEmailService.sendEmail(
                    user.getEmail(),
                    "Welcome to AnnSevak - Registration Successful",
                    emailContent
            );
        } catch (Exception e) {
            logger.error(
                    "Welcome email could not be sent to registered user. User ID: {}",
                    user.getId(),
                    e
            );
        }

        return "redirect:/login?registered=true";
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

    private void savePhoto(User user, MultipartFile photo) throws IOException {

        if (photo == null || photo.isEmpty()) {
            return;
        }

        // Maximum file size: 5 MB
        if (photo.getSize() > 5L * 1024 * 1024) {
            throw new IllegalArgumentException(
                    "Profile photo size must not exceed 5 MB."
            );
        }

        String contentType = photo.getContentType();

        if (!"image/jpeg".equalsIgnoreCase(contentType)
                && !"image/png".equalsIgnoreCase(contentType)) {
            throw new IllegalArgumentException(
                    "Only JPG and PNG images are allowed."
            );
        }

        byte[] imageBytes = photo.getBytes();

        // Verify actual image format and dimensions
        try (ImageInputStream input = ImageIO.createImageInputStream(
                new ByteArrayInputStream(imageBytes))) {

            if (input == null) {
                throw new IllegalArgumentException("Invalid image file.");
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Invalid image file.");
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input);

                String format = reader.getFormatName();

                boolean isJpeg = "JPEG".equalsIgnoreCase(format)
                        && "image/jpeg".equalsIgnoreCase(contentType);

                boolean isPng = "PNG".equalsIgnoreCase(format)
                        && "image/png".equalsIgnoreCase(contentType);

                if (!isJpeg && !isPng) {
                    throw new IllegalArgumentException(
                            "Image content does not match JPG or PNG format."
                    );
                }

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                long totalPixels = (long) width * height;

                if (width <= 0 || height <= 0
                        || width > 6000 || height > 6000
                        || totalPixels > 25_000_000L) {

                    throw new IllegalArgumentException(
                            "Image dimensions are too large."
                    );
                }

                BufferedImage decodedImage = reader.read(0);

                if (decodedImage == null) {
                    throw new IllegalArgumentException("Invalid image file.");
                }

            } finally {
                reader.dispose();
            }
        }

        // Upload validated profile photo to Cloudinary
        String imageUrl = cloudinaryService.uploadImage(
                photo,
                "annsavak/owners"
        );

        user.setOwnerPhoto(imageUrl);
    }

   /* private void savePhoto(User user, MultipartFile photo) throws IOException {
        if (photo == null || photo.isEmpty()) {
            return;
        }

        // Maximum file size: 5 MB
        if (photo.getSize() > 5L * 1024 * 1024) {
            throw new IllegalArgumentException(
                    "Profile photo size must not exceed 5 MB."
            );
        }

        String contentType = photo.getContentType();

        if (!"image/jpeg".equalsIgnoreCase(contentType)
                && !"image/png".equalsIgnoreCase(contentType)) {
            throw new IllegalArgumentException(
                    "Only JPG and PNG images are allowed."
            );
        }

        byte[] imageBytes = photo.getBytes();
        String extension;

        // Verify actual image format and dimensions
        try (ImageInputStream input = ImageIO.createImageInputStream(
                new ByteArrayInputStream(imageBytes))) {

            if (input == null) {
                throw new IllegalArgumentException("Invalid image file.");
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Invalid image file.");
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(input);

                String format = reader.getFormatName();

                boolean isJpeg = "JPEG".equalsIgnoreCase(format)
                        && "image/jpeg".equalsIgnoreCase(contentType);

                boolean isPng = "PNG".equalsIgnoreCase(format)
                        && "image/png".equalsIgnoreCase(contentType);

                if (!isJpeg && !isPng) {
                    throw new IllegalArgumentException(
                            "Image content does not match JPG or PNG format."
                    );
                }

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                long totalPixels = (long) width * height;

                if (width <= 0 || height <= 0
                        || width > 6000 || height > 6000
                        || totalPixels > 25_000_000L) {
                    throw new IllegalArgumentException(
                            "Image dimensions are too large."
                    );
                }

                BufferedImage decodedImage = reader.read(0);

                if (decodedImage == null) {
                    throw new IllegalArgumentException("Invalid image file.");
                }

                extension = isPng ? ".png" : ".jpg";

            } finally {
                reader.dispose();
            }
        }

        // Save validated image
        Path uploadPath = Paths.get("uploads").toAbsolutePath().normalize();
        Files.createDirectories(uploadPath);

        String fileName = UUID.randomUUID() + extension;
        Path filePath = uploadPath.resolve(fileName).normalize();

        if (!filePath.startsWith(uploadPath)) {
            throw new IOException("Invalid upload path.");
        }

        try (var in = new ByteArrayInputStream(imageBytes)) {
            Files.copy(in, filePath);
        }

        user.setOwnerPhoto(fileName);
    }*/
}