-- PostgreSQL 初始化占位脚本
-- docker-compose.yml 的 02-data.sql 默认挂载此文件，避免宿主机文件不存在时初始化失败。
-- 需要导入演示/业务初始数据时，在 .env 中把 QA_INIT_SQL 指向实际 SQL 文件即可。
SELECT 1;
