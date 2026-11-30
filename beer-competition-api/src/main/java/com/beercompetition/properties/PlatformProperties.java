package com.beercompetition.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 平台自营赛事对外展示信息。
 */
@Data
@ConfigurationProperties(prefix = "app.platform")
public class PlatformProperties {

    /**
     * 平台小秘书微信号，用于平台自营赛事的咨询联系。
     */
    private String serviceWechat = "beerxms";
}
