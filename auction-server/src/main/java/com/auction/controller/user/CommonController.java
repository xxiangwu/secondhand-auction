package com.auction.controller.user;

import com.auction.annotation.RequireRole;
import com.auction.enumeration.ResultCode;
import com.auction.enumeration.UserRole;
import com.auction.result.Result;
import com.auction.utils.AliOssUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 用户端-通用文件上传接口（仅用户端使用阿里云 OSS 上传商品图/头像）
 *
 */
@Slf4j
@RestController
@RequestMapping("/user/common")
public class CommonController {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp", ".gif");

    private final AliOssUtil aliOssUtil;
    public CommonController(AliOssUtil aliOssUtil) {this.aliOssUtil = aliOssUtil;}

    /**
     * 上传图片
     * @param file
     * @return
     */
    @RequireRole(UserRole.USER)
    @PostMapping("/upload")
    public Result<String> upload(MultipartFile file){
        if (file == null || file.isEmpty()) {
            return Result.fail(ResultCode.BAD_REQUEST, "上传文件不能为空");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.contains(".")) {
            return Result.fail(ResultCode.BAD_REQUEST, "文件名不合法，请上传图片文件");
        }
        String extension = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return Result.fail(ResultCode.BAD_REQUEST, "仅支持上传 jpg/jpeg/png/webp/gif 格式图片");
        }
        try {
            String fileName = UUID.randomUUID().toString() + extension;
            //文件请求路径
            String filePath = aliOssUtil.upload(file.getBytes(), fileName);
            return Result.success(filePath);
        }catch (IOException e) {
            log.error("上传图片失败", e);
        }
        return Result.fail(ResultCode.BAD_REQUEST, "上传图片失败");
    }
}
