package vn.rikkei.libra.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RecommendationRequest(
        @NotBlank(message = "query là bắt buộc")
        @Size(max = 500, message = "query tối đa 500 ký tự")
        String query,
        @Min(value = 1, message = "limit phải từ 1 đến 5")
        @Max(value = 5, message = "limit phải từ 1 đến 5")
        Integer limit) {

    public int resolvedLimit() {
        return limit == null ? 3 : limit;
    }
}
