export interface Scene {
    id?: string,       // 场景id
    projectId?: string,       // 所属项目id
    name?: string,       // 场景名称
    parentId?: string,       // 父场景id
    description?: string,       // 场景描述
    sort?: number,       // 排序
    sceneType?: string,       // 场景类型
    sceneCategory?: string,   // 场景分类：UI/API
    sceneSetting?: string,   // 场景配置（接口传输为 JSON 字符串）
    deriveFrom?: number,       // AI 派生来源场景id（NULL=非派生，scene 表 derive_from 列）
    createAt?: number | string,       // 创建时间
    createUserId?: string,       // 创建人id
    updateUserId?: string,       // 更新人id
    isDeleted?: number,
    deletedAt?: number | string,
}