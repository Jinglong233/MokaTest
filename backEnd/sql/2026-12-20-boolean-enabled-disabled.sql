-- ============================================================
-- boolean 标志位迁移（2026-12-20）
-- 目标：
--   global_var.disabled    smallint(0/1) -> boolean
--   plan_webhook.enabled   smallint(1/0) -> boolean
-- 说明：新建库由 mokatest_full_schema.sql 直接建为 boolean；
--       本脚本可重复执行，已转换的列会自动跳过类型变更。
-- ============================================================

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'global_var'
          AND column_name = 'disabled'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'global_var'
              AND column_name = 'disabled'
              AND data_type IN ('smallint', 'integer', 'bigint')
        ) THEN
            ALTER TABLE global_var ALTER COLUMN disabled DROP DEFAULT;
            ALTER TABLE global_var ALTER COLUMN disabled TYPE boolean USING (disabled <> 0);
        END IF;
        ALTER TABLE global_var ALTER COLUMN disabled SET DEFAULT false;
        COMMENT ON COLUMN global_var.disabled IS '是否禁用';
    END IF;
END $$;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'plan_webhook'
          AND column_name = 'enabled'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'plan_webhook'
              AND column_name = 'enabled'
              AND data_type IN ('smallint', 'integer', 'bigint')
        ) THEN
            ALTER TABLE plan_webhook ALTER COLUMN enabled DROP DEFAULT;
            ALTER TABLE plan_webhook ALTER COLUMN enabled TYPE boolean USING (enabled <> 0);
        END IF;
        ALTER TABLE plan_webhook ALTER COLUMN enabled SET DEFAULT true;
        COMMENT ON COLUMN plan_webhook.enabled IS '是否启用：true-启用 false-禁用';
    END IF;
END $$;

-- 执行后校验：
-- SELECT table_name, column_name, data_type, column_default
-- FROM information_schema.columns
-- WHERE table_name IN ('global_var', 'plan_webhook')
--   AND column_name IN ('disabled', 'enabled');
-- 预期：boolean / false 与 boolean / true