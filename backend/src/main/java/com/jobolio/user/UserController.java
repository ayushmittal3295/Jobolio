package com.jobolio.user;

import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public UserDtos.UserDto getMe() {
        return userService.getUserProfile(SecurityUtils.getCurrentUserId());
    }

    @PutMapping("/me/profile")
    public UserDtos.UserDto updateProfile(@Valid @RequestBody UserDtos.UpdateProfileRequest req) {
        return userService.updateProfile(SecurityUtils.getCurrentUserId(), req);
    }

    @PutMapping("/me/preferences")
    public UserDtos.PreferencesDto updatePreferences(@Valid @RequestBody UserDtos.UpdatePreferencesRequest req) {
        return userService.updatePreferences(SecurityUtils.getCurrentUserId(), req);
    }

    @PostMapping("/me/password")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody UserDtos.ChangePasswordRequest req) {
        userService.changePassword(SecurityUtils.getCurrentUserId(), req);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
    }

    @DeleteMapping("/me")
    public ResponseEntity<Map<String, String>> deleteAccount() {
        userService.deleteAccount(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(Map.of("message", "Account deleted"));
    }
}
