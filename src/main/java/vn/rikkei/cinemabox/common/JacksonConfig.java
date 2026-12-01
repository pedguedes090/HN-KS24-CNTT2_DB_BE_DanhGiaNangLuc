package vn.rikkei.cinemabox.common;

import com.fasterxml.jackson.databind.DeserializationFeature;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình Jackson cho body JSON của API.
 *
 * Mặc định Jackson tự cắt số thập phân khi gán vào trường số nguyên, nên {"quantity": 1.5} sẽ thành 1
 * và request sai kiểu dữ liệu vẫn được chấp nhận. Tắt ACCEPT_FLOAT_AS_INT để 1.5 bị từ chối ngay khi
 * đọc body: Spring ném HttpMessageNotReadableException, GlobalExceptionHandler trả 400 BAD_REQUEST.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer strictIntegerDeserialization() {
        return builder -> builder.featuresToDisable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
    }
}
