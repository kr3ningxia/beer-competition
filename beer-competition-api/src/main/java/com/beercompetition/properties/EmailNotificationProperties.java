package com.beercompetition.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.mail.notification")
public class EmailNotificationProperties {

    private boolean enabled = true;
    /**
     * 新报名提醒开关，可独立于厂商定时通知启用。
     */
    private boolean registrationNotificationEnabled = false;
    private int batchSize = 20;
    private int maxAttempts = 5;
    private int retryDelayMinutes = 5;
    private String portalBaseUrl = "http://localhost:5173";
    /**
     * 平台自营赛事新报名提醒的默认收件邮箱。
     */
    private String organizerDefaultRecipient;
}
