-- ============================================================
-- 移除测试用例的预计耗时字段（2026-12-17）
-- 用途：在已有数据的库上删除 test_case.expect_duration。
--       新建库无需执行，直接使用已移除该列的 mokatest_full_schema.sql。
-- ============================================================

ALTER TABLE test_case DROP COLUMN IF EXISTS expect_duration;
