
package com.AnnSavak.AnnSavak.security;

import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import java.util.Map;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class RecaptchaValidationFilter extends OncePerRequestFilter {

    private static final String VERIFY_URL =
            "https://www.google.com/recaptcha/api/siteverify";

    private static final HttpClient HTTP_CLIENT =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

    private final String secretKey;

    private final String expectedHostname;

    public RecaptchaValidationFilter(String secretKey,String expectedHostname) {

        this.secretKey = secretKey;
        this.expectedHostname=expectedHostname;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        boolean isPost =
                "POST".equalsIgnoreCase(request.getMethod());

        String path = request.getServletPath();

        boolean isLogin = "/login".equals(path);

        boolean isRegister = "/register".equals(path);

        boolean isForgotPassword = "/forgot-password".equals(path);

        return !(isPost &&
                (isLogin || isRegister || isForgotPassword));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String captchaToken =
                request.getParameter("g-recaptcha-response");

        boolean valid = verifyCaptcha(captchaToken, expectedHostname);

        if (!valid) {

            String redirectPage = "/login";

            String path = request.getServletPath();

            if ("/register".equals(path)) {
                redirectPage = "/register";

            } else if ("/forgot-password".equals(path)) {
                redirectPage = "/forgot-password";
            }

            response.sendRedirect(
                    request.getContextPath() + redirectPage + "?error=captcha"
            );

            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean verifyCaptcha(String token, String expectedHostname) {

        if (secretKey == null || secretKey.isBlank()
                || token == null || token.isBlank()
                || expectedHostname == null || expectedHostname.isBlank()) {
            return false;
        }

        try {
            String requestBody =
                    "secret=" + URLEncoder.encode(
                            secretKey, StandardCharsets.UTF_8)
                            + "&response=" + URLEncoder.encode(
                            token, StandardCharsets.UTF_8);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(VERIFY_URL))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type",
                            "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> result = HTTP_CLIENT.send(
                    httpRequest,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (result.statusCode() != 200) {
                return false;
            }

            String json = result.body();

            JsonParser jsonParser = JsonParserFactory.getJsonParser();

            Map<String, Object> responseMap = jsonParser.parseMap(json);

            Object successValue = responseMap.get("success");
            Object hostnameValue = responseMap.get("hostname");

            if (!(successValue instanceof Boolean success) || !success) {
                return false;
            }

            if (!(hostnameValue instanceof String verifiedHostname)) {
                return false;
            }

            return verifiedHostname.equalsIgnoreCase(expectedHostname);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;

        } catch (Exception e) {
            return false;
        }
    }
}
