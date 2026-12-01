-- I1. Phim khởi chiếu trong tháng 11/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title,
       m.genre,
       m.release_date
FROM movies m
WHERE m.release_date >= DATE '2026-11-01'
  AND m.release_date <  DATE '2026-12-01'
ORDER BY m.release_date ASC, m.title ASC;
