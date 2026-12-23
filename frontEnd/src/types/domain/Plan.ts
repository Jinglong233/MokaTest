import {SceneExecuteType} from "@/types/enum/task/SceneExecuteType";
import {TaskType} from "@/types/enum/task/TaskType";

export class Plan {
    /**
     * id
     */
    id?: number;

    /**
     * 所属项目 ID
     */
    projectId?: number;

    /**
     * 关联计划配置信息（SceneSetting 序列化后的 JSON 字符串）
     */
    planRunningSetting?: string;

    /**
     * 计划名称
     */
    planName?: string;

    /**
     * cron表达式
     */
    cronExpression: string = '0 * * * * *';

    /**
     * 计划描述
     */
    description?: string;

    /**
     * 场景执行类型（顺序、并发）
     */
    executionType: SceneExecuteType = SceneExecuteType.ORDER;

    /**
     * 场景状态提取
     */
    sceneStatusExtract?: number | null;

    /**
     * 场景 ID 列表的 JSON 字符串，顺序即执行顺序
     */
    params?: string | null;

    /**
     * 任务类型
     */
    taskType: TaskType = TaskType.NORMAL;

    /**
     * 计划分类：UI / API / MIXED
     */
    planCategory?: string;

    /**
     * 状态：NOT_STARTED / IN_PROGRESS
     */
    status?: string;

    /**
     * 定时调度开关：0 / 1
     */
    isActive?: number;

    /**
     * 执行后是否发送 Webhook 通知：0 / 1
     */
    webhookEnabled?: number;

    /**
     * 关联的 Webhook 配置ID，逗号分隔（如 "1,2"）
     */
    webhookIds?: string | null;

    /**
     * 创建人id
     */
    createUserId?: number;

    /**
     * 更新人id
     */
    updateUserId?: number;

    /**
     * 创建时间：yyyy-MM-dd HH:mm:ss
     */
    createdAt?: string;

    /**
     * 更新时间：yyyy-MM-dd HH:mm:ss
     */
    updatedAt?: string;

}