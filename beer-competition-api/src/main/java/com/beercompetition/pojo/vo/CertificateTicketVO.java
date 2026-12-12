package com.beercompetition.pojo.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 文件直连票据。direct 为 false 时前端回退到原下载接口。
 */
@Data
@Builder
public class CertificateTicketVO {

    private boolean direct;
    private String url;
    private String fileName;
    private String contentType;
    private Long expiresAt;
}
