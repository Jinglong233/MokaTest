-- AI 接口用例类型编码（生成前用户勾选细分类型，采纳后保留在接口用例行上用于分类展示与筛选）
alter table api_request add column if not exists case_type varchar(40) null;
comment on column api_request.case_type is 'AI 生成用例的细分类型编码（如 INVALID_VALUE、STRING_TOO_LONG），普通接口为 null';
