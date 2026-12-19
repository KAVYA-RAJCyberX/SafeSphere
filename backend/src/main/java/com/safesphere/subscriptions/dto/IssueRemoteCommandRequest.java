package com.safesphere.subscriptions.dto;

import com.safesphere.subscriptions.RemoteCommandType;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record IssueRemoteCommandRequest(
        @NotNull RemoteCommandType commandType,
        String reason,
        LocalDate newExpiryDate,
        Integer maxCameras,
        Integer maxSites,
        Integer maxUsers,
        List<String> enabledModules,
        Integer ttlMinutes
) {
}
