package com.auction.controller.common;

import com.auction.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@Tag(name = "通用-系统健康检查")
@RestController
@RequestMapping("/common")
public class HealthController {

    @Operation(summary = "服务健康检查（公开接口）")
    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        return Result.success(Map.of(
                "status", "UP",
                "service", "secondhand-auction",
                "time", LocalDateTime.now().toString()
        ));
    }
}
