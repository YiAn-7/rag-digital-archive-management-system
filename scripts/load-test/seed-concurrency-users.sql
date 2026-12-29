-- 仅对独立毕业设计演示数据库运行；复制 V2 演示员工的 BCrypt 哈希，账号密码均为 password。
INSERT IGNORE INTO sys_user (username, password_hash, enabled, department_id)
SELECT CONCAT('load.employee.', LPAD(seq.n, 2, '0')), source_user.password_hash, 1, source_user.department_id
FROM (
  SELECT 1 AS n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
  UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
  UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
  UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
) AS seq
CROSS JOIN sys_user AS source_user
WHERE source_user.username = 'demo.employee';

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys_user AS u
JOIN sys_role AS r ON r.code = 'EMPLOYEE'
WHERE u.username LIKE 'load.employee.%';
