-- ============================================================
-- AI 功能剥离：存量库清理脚本（2026-12-09）
-- 用途：在已有数据的库上移除 AI 功能的表、列与权限数据。
--       新建库无需执行，直接使用清洗后的 mokatest_full_schema.sql。
-- ============================================================

-- 一、AI 专表（11 张，含数据）
DROP TABLE IF EXISTS ai_chat_message;
DROP TABLE IF EXISTS ai_chat_session;
DROP TABLE IF EXISTS ai_chat_memory;
DROP TABLE IF EXISTS ai_requirement_review;
DROP TABLE IF EXISTS knowledge_chunk;
DROP TABLE IF EXISTS knowledge_doc;
DROP TABLE IF EXISTS ai_skill_definition;
DROP TABLE IF EXISTS ai_adoption_detail;
DROP TABLE IF EXISTS ai_generation_record;
DROP TABLE IF EXISTS ai_usage_log;
DROP TABLE IF EXISTS ai_config;

-- 二、共享表上的 AI 列
ALTER TABLE requirement DROP COLUMN ai_review_status, DROP COLUMN ai_review_score, DROP COLUMN ai_review_time;
ALTER TABLE scene DROP COLUMN derive_from;
ALTER TABLE report DROP COLUMN ai_summary;

-- 三、AI 权限数据（先删角色关联，再删权限本身）
DELETE FROM role_permission
WHERE permission_id IN (
    SELECT id FROM permission
    WHERE code IN ('qa:ai:use', 'project:aiconfig:update')
       OR code = 'knowledge' OR code LIKE 'knowledge:%'
);
DELETE FROM permission
WHERE code IN ('qa:ai:use', 'project:aiconfig:update')
   OR code = 'knowledge' OR code LIKE 'knowledge:%';
