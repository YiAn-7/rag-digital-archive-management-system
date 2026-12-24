INSERT INTO sys_department(id, name) VALUES (100, '综合档案部');
INSERT INTO sys_role(id, code, name) VALUES
 (101, 'EMPLOYEE', '档案员工'), (102, 'DEPARTMENT_LEADER', '部门负责人'),
 (103, 'ARCHIVE_ADMIN', '档案管理员'), (104, 'SYSTEM_ADMIN', '系统管理员');
-- Demo password for every enabled account is "password". Change these accounts before deployment.
INSERT INTO sys_user(id, username, password_hash, enabled, department_id) VALUES
 (101, 'demo.employee', '$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy', 1, 100),
 (102, 'demo.leader', '$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy', 1, 100),
 (103, 'demo.archive', '$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy', 1, 100),
 (104, 'demo.system', '$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy', 1, 100),
 (105, 'demo.disabled', '$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy', 0, 100);
INSERT INTO sys_user_role(user_id, role_id) VALUES (101,101), (102,102), (103,103), (104,104);
