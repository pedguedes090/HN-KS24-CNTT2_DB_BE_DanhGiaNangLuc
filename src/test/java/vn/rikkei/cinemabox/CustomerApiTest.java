package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Test API khách hàng (Mục 4.2.4) và các lỗi đầu vào phải trả 400, không được trả 500. */
@SpringBootTest
@AutoConfigureMockMvc
class CustomerApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String email() {
        return "khach-" + UUID.randomUUID() + "@example.com";
    }

    private long soKhachTheoEmail(String email) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM customers WHERE email = ?", Long.class, email);
        return count == null ? 0 : count;
    }

    @Test
    @DisplayName("Tạo khách hợp lệ: 201, mặc định STANDARD, đọc lại được")
    void taoKhachHopLe_tra201_macDinhSTANDARD() throws Exception {
        String email = email();
        String body = "{\"fullName\":\"  Trần Thị Thu  \",\"email\":\"" + email + "\",\"phone\":\"0912345678\"}";

        String response = mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        int id = JsonPath.read(response, "$.id");

        mvc.perform(get("/api/customers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"));
    }

    @Test
    @DisplayName("Email trùng trả 409 CONFLICT và không tạo bản ghi thứ hai")
    void trungEmail_tra409() throws Exception {
        String email = email();
        String body = "{\"fullName\":\"Lê Văn A\",\"email\":\"" + email + "\"}";

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        assertEquals(1, soKhachTheoEmail(email));
    }

    @Test
    @DisplayName("Dữ liệu sai trả 400 VALIDATION_FAILED, details nêu đúng từng trường")
    void duLieuSai_tra400_voiDetailsTungTruong() throws Exception {
        String email = email();
        String body = "{\"fullName\":\" A \",\"email\":\"khong-phai-email\",\"phone\":\"12345\",\"memberLevel\":\"VIP\"}";

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        org.hamcrest.Matchers.hasItems("fullName", "email", "phone", "memberLevel")));
        assertEquals(0, soKhachTheoEmail(email));
    }

    @Test
    @DisplayName("memberLevel rỗng hoặc toàn khoảng trắng trả 400, không mặc định thành STANDARD")
    void memberLevelRong_tra400() throws Exception {
        for (String memberLevel : List.of("", "   ")) {
            String email = email();
            String body = "{\"fullName\":\"Phạm Văn B\",\"email\":\"" + email + "\",\"memberLevel\":\"" + memberLevel + "\"}";

            mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.details[0].field").value("memberLevel"));

            assertEquals(0, soKhachTheoEmail(email), "Không được tạo bản ghi khi memberLevel sai");
        }
    }

    @Test
    @DisplayName("Body không phải JSON trả 400, không trả 500")
    void bodyKhongPhaiJson_tra400_khongTra500() throws Exception {
        mvc.perform(post("/api/customers").contentType(MediaType.TEXT_PLAIN).content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("Xem chi tiết: id không tồn tại trả 404 NOT_FOUND")
    void xemChiTiet_khongTonTai_tra404() throws Exception {
        mvc.perform(get("/api/customers/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("Danh sách: mặc định page=0 size=8, email tăng dần, trang vượt trả content rỗng")
    void danhSach_phanTrang_vaThamSoSai() throws Exception {
        long tong = jdbc.queryForObject("SELECT COUNT(*) FROM customers", Long.class);

        String response = mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andReturn().getResponse().getContentAsString();

        List<String> emails = JsonPath.read(response, "$.content[*].email");
        List<String> sapXep = emails.stream().sorted().toList();
        assertEquals(sapXep, emails, "Danh sách phải sắp xếp theo email tăng dần");
        assertEquals(tong, ((Number) JsonPath.read(response, "$.totalElements")).longValue());

        mvc.perform(get("/api/customers?page=99&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value((int) tong));

        for (String query : List.of("?page=-1", "?size=0", "?size=31", "?page=abc")) {
            mvc.perform(get("/api/customers" + query))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        }
    }

    @Test
    @DisplayName("Trang cuối có đúng số phần tử còn lại")
    void trangCuoi_dungSoPhanTu() throws Exception {
        long tong = jdbc.queryForObject("SELECT COUNT(*) FROM customers", Long.class);
        int size = 3;
        int page = (int) Math.max(0, (tong - 1) / size);

        String response = mvc.perform(get("/api/customers?page=" + page + "&size=" + size))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<?> content = JsonPath.read(response, "$.content");
        assertTrue(content.size() >= 1 && content.size() <= size);
        assertEquals(page, (int) JsonPath.read(response, "$.page"));
    }
}
