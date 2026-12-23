<template>
  <div class="webhook-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.webhook']"/>
    <Card class="webhook-card" variant="borderless">
      <template #title>
        <span class="webhook-card-title">Webhook 通知配置</span>
      </template>
      <template #extra>
        <Space :size="12" wrap>
          <Input
              v-model:value="searchKeyword"
              placeholder="搜索配置名称"
              allow-clear
              style="width: 220px"
          >
            <template #prefix>
              <SearchOutline/>
            </template>
          </Input>
          <Select
              v-model:value="statusFilter"
              :options="statusFilterOptions"
              style="width: 120px"
          />
          <Button type="primary" @click="openEdit()">
            <template #icon>
              <AddOutline/>
            </template>
            新增配置
          </Button>
        </Space>
      </template>

      <div class="webhook-table-wrap">
        <Table
            row-key="id"
            size="middle"
            :columns="columns"
            :data-source="filteredList"
            :loading="loading"
            :pagination="false"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'">
              <div class="webhook-name-cell">
                <span class="webhook-name">{{ record.name }}</span>
                <span class="webhook-url" :title="record.url">{{ record.url }}</span>
              </div>
            </template>
            <template v-else-if="column.key === 'type'">
              <Tag :color="(record.type && TYPE_TAG[record.type]) || 'default'">
                {{ (record.type && typeLabelMap[record.type]) || record.type }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'notifyOn'">
              <Space v-if="record.notifyOn" :size="4">
                <Tag v-for="item in String(record.notifyOn).split(',')" :key="item"
                     :color="item === 'SUCCESS' ? 'green' : 'red'">
                  {{ item === 'SUCCESS' ? '执行成功' : item === 'FAILURE' ? '执行失败' : item }}
                </Tag>
              </Space>
              <span v-else class="cell-empty">-</span>
            </template>
            <template v-else-if="column.key === 'enabled'">
              <Switch
                  :checked="!!record.enabled"
                  :loading="record.id != null && !!toggleLoading[record.id]"
                  size="small"
                  @change="(checked: boolean) => handleToggleEnabled(record, checked)"
              />
            </template>
            <template v-else-if="column.key === 'operations'">
              <Space :size="4">
                <Button
                    size="small"
                    type="link"
                    :loading="record.id != null && !!testLoading[record.id]"
                    @click="handleTest(record)"
                >测试</Button>
                <Button size="small" type="link" @click="openEdit(record)">编辑</Button>
                <Popconfirm title="确认删除该 Webhook 配置吗？" @confirm="handleDelete(record.id as number)">
                  <Button size="small" type="link" danger>删除</Button>
                </Popconfirm>
              </Space>
            </template>
          </template>
        </Table>
      </div>
    </Card>

    <!-- 新增/编辑弹窗 -->
    <Modal
        v-model:open="editVisible"
        :title="editForm.id ? '编辑 Webhook 配置' : '新增 Webhook 配置'"
        :width="560"
        ok-text="确定"
        cancel-text="取消"
        @ok="handleModalOk"
    >
      <Form
          ref="editFormRef"
          :model="editForm"
          layout="vertical"
          :rules="editRules"
      >
        <FormItem name="name" label="配置名称" required>
          <Input
              v-model:value="editForm.name"
              placeholder="如：钉钉-测试群"
          />
        </FormItem>

        <FormItem name="type" label="平台类型" required>
          <Select v-model:value="editForm.type" :options="typeOptions" placeholder="请选择平台类型"/>
        </FormItem>

        <FormItem name="url" label="Webhook URL" required>
          <Input
              v-model:value="editForm.url"
              placeholder="https://oapi.dingtalk.com/robot/send?access_token=xxx"
          />
        </FormItem>

        <FormItem name="secret" label="签名密钥">
          <InputPassword
              v-model:value="editForm.secret"
              placeholder="开启加签安全设置时填写（选填）"
          />
          <div v-if="editForm.id" class="form-field-hint">当前版本编辑保存不会更新密钥，如需更换请新建配置</div>
        </FormItem>

        <FormItem name="notifyOnArray" label="触发时机" required>
          <CheckboxGroup v-model:value="editForm.notifyOnArray">
            <Space>
              <Checkbox value="SUCCESS">执行成功</Checkbox>
              <Checkbox value="FAILURE">执行失败</Checkbox>
            </Space>
          </CheckboxGroup>
        </FormItem>

        <FormItem
            v-if="editForm.type === 'DINGTALK' || editForm.type === 'WECHAT'"
            name="atMobiles"
            label="@指定人手机号"
        >
          <Input
              v-model:value="editForm.atMobiles"
              placeholder="多个手机号用逗号分隔，如：13800138000,13900139000"
          />
        </FormItem>

        <FormItem name="enabled" label="是否启用">
          <Switch v-model:checked="editForm.enabled" checked-children="启用" un-checked-children="禁用"/>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanWebhook' };
</script>

<script lang="ts" setup>
import { ref, onMounted, onActivated, reactive, computed } from 'vue';
import { AddOutline, SearchOutline } from '@vicons/ionicons5';
import {
  App,
  Button,
  Card,
  Checkbox,
  CheckboxGroup,
  Form,
  FormItem,
  Input,
  InputPassword,
  Modal,
  Popconfirm,
  Select,
  Space,
  Switch,
  Table,
  Tag,
} from 'antdv-next';
import { useProjectStore } from '@/store';
import {
  listPlanWebhooks,
  savePlanWebhook,
  updatePlanWebhook,
  deletePlanWebhook,
  testPlanWebhook,
} from '@/api/MyApi/planWebhook';
import { PlanWebhook } from '@/types/domain/PlanWebhook';

const projectStore = useProjectStore();
const { message } = App.useApp();
const loading = ref(false);
const webhookList = ref<PlanWebhook[]>([]);
const searchKeyword = ref('');
const statusFilter = ref<'all' | 'enabled' | 'disabled'>('all');
const testLoading = ref<Record<number, boolean>>({});
const toggleLoading = ref<Record<number, boolean>>({});

const statusFilterOptions = [
  { label: '全部状态', value: 'all' },
  { label: '已启用', value: 'enabled' },
  { label: '已禁用', value: 'disabled' },
];

const typeOptions = [
  { label: '钉钉', value: 'DINGTALK' },
  { label: '企业微信', value: 'WECHAT' },
  { label: '飞书', value: 'FEISHU' },
  { label: '自定义 URL', value: 'CUSTOM' },
];

/**
 * 平台类型颜色映射
 */
const TYPE_TAG: Record<string, string> = {
  DINGTALK: 'blue',
  WECHAT: 'green',
  FEISHU: 'orange',
  CUSTOM: 'default',
};

/**
 * 平台类型中文映射
 */
const typeLabelMap: Record<string, string> = {
  DINGTALK: '钉钉',
  WECHAT: '企业微信',
  FEISHU: '飞书',
  CUSTOM: '自定义',
};

const columns = [
  { title: '配置名称', key: 'name', ellipsis: true },
  { title: '平台类型', key: 'type', width: 110 },
  { title: '触发时机', key: 'notifyOn', width: 180 },
  { title: '启用', key: 'enabled', width: 80 },
  { title: '更新时间', key: 'updateTime', dataIndex: 'updateTime', width: 180 },
  { title: '操作', key: 'operations', width: 170 },
];

const filteredList = computed(() => {
  return webhookList.value.filter((item) => {
    if (statusFilter.value === 'enabled' && !item.enabled) return false;
    if (statusFilter.value === 'disabled' && item.enabled) return false;
    const kw = searchKeyword.value.trim().toLowerCase();
    if (kw && !(item.name || '').toLowerCase().includes(kw)) return false;
    return true;
  });
});

const editVisible = ref(false);
const editFormRef = ref<any>(null);

/**
 * 编辑表单数据
 * notifyOnArray 为前端展示用的数组，提交时转为逗号分隔字符串
 */
const editForm = reactive<{
  id?: number;
  projectId?: number;
  name: string;
  enabled: boolean;
  type: string;
  url: string;
  secret: string;
  notifyOnArray: string[];
  atMobiles: string;
}>({
  name: '',
  enabled: true,
  type: 'DINGTALK',
  url: '',
  secret: '',
  notifyOnArray: ['SUCCESS', 'FAILURE'],
  atMobiles: '',
});

/**
 * 表单校验规则
 */
const editRules = {
  name: [{ required: true, message: '配置名称不能为空', trigger: ['input', 'blur'] }],
  type: [{ required: true, message: '请选择平台类型', trigger: ['change', 'blur'] }],
  url: [
    { required: true, message: 'Webhook URL 不能为空', trigger: ['input', 'blur'] },
    {
      // antdv-next 要求自定义校验返回 Promise，不能用 Error/true 返回值风格
      validator: async (_rule: any, value: string) => {
        if (value && !/^https?:\/\//i.test(value)) {
          throw new Error('URL 必须以 http:// 或 https:// 开头');
        }
      },
      trigger: ['input', 'blur'],
    },
  ],
  notifyOnArray: [
    {
      validator: async (_rule: any, value: string[]) => {
        if (!value || value.length === 0) {
          throw new Error('请至少选择一种触发时机');
        }
      },
      trigger: ['change', 'blur'],
    },
  ],
};

/**
 * 加载列表数据
 */
const loadList = async () => {
  loading.value = true;
  try {
    const res = await listPlanWebhooks(projectStore.getProjectId);
    webhookList.value = res.data || [];
  } catch (e) {
    console.error('加载 Webhook 配置失败', e);
    message.error('加载失败');
  } finally {
    loading.value = false;
  }
};

/**
 * 打开编辑弹窗
 * @param record 编辑时的记录，为空表示新增
 */
const openEdit = (record?: PlanWebhook) => {
  editVisible.value = true;
  // 重置表单
  Object.assign(editForm, {
    id: undefined,
    projectId: projectStore.getProjectId,
    name: '',
    enabled: true,
    type: 'DINGTALK',
    url: '',
    secret: '',
    notifyOnArray: ['SUCCESS', 'FAILURE'],
    atMobiles: '',
  });
  // 如果是编辑，回填数据
  if (record) {
    Object.assign(editForm, {
      id: record.id,
      projectId: record.projectId,
      name: record.name,
      enabled: record.enabled,
      type: record.type,
      url: record.url,
      secret: record.secret,
      atMobiles: record.atMobiles || '',
      // notifyOn 是逗号分隔字符串，转为数组
      notifyOnArray: record.notifyOn ? record.notifyOn.split(',') : ['SUCCESS', 'FAILURE'],
    });
  }
  // 清除校验状态
  editFormRef.value?.clearValidate?.();
};

/**
 * 弹窗确认前的校验与提交；返回 false 阻止弹窗关闭
 */
const handleEditBeforeOk = async () => {
  try {
    await editFormRef.value?.validate?.();
  } catch {
    return false;
  }

  const withAtMobiles = editForm.type === 'DINGTALK' || editForm.type === 'WECHAT';
  // 构造提交对象
  const payload: PlanWebhook = {
    id: editForm.id,
    projectId: editForm.projectId ?? projectStore.getProjectId ?? undefined,
    name: editForm.name,
    enabled: editForm.enabled,
    type: editForm.type,
    url: editForm.url.trim(),
    secret: editForm.secret?.trim() || undefined,
    // notifyOnArray 转为逗号分隔字符串
    notifyOn: editForm.notifyOnArray.join(','),
    // 非钉钉/企微场景下清空 @手机号（编辑时传空串覆盖旧值）
    atMobiles: withAtMobiles ? (editForm.atMobiles?.trim() || undefined) : (editForm.id ? '' : undefined),
  };

  try {
    const isEdit = !!editForm.id;
    const res = isEdit
        ? await updatePlanWebhook(payload)
        : await savePlanWebhook(payload);

    if (res.data === true) {
      message.success(isEdit ? '更新成功' : '新增成功');
      await loadList();
      return true;
    }
    message.error('操作失败');
    return false;
  } catch (e: any) {
    message.error(e?.msg || '操作失败');
    return false;
  }
};

const handleModalOk = async () => {
  const ok = await handleEditBeforeOk();
  if (ok !== false) {
    editVisible.value = false;
  }
};

/**
 * 列表内直接切换启用状态（即时保存）
 */
const handleToggleEnabled = async (record: PlanWebhook, checked: boolean) => {
  if (record.id == null) return;
  const id = record.id;
  toggleLoading.value[id] = true;
  try {
    const res = await updatePlanWebhook({ ...record, enabled: checked });
    if (res.data === true) {
      message.success(checked ? '已启用' : '已禁用');
      await loadList();
    } else {
      message.error('操作失败');
    }
  } catch (e) {
    // 拦截器已统一提示错误信息
  } finally {
    toggleLoading.value[id] = false;
  }
};

/**
 * 删除配置
 */
const handleDelete = async (id: number) => {
  try {
    const res = await deletePlanWebhook(id);
    if (res.data === true) {
      message.success('删除成功');
      await loadList();
    } else {
      message.error('删除失败');
    }
  } catch (e: any) {
    message.error(e?.msg || '删除失败');
  }
};

/**
 * 测试发送
 */
const handleTest = async (record: PlanWebhook) => {
  if (record.id == null) return;
  const id = record.id;
  testLoading.value[id] = true;
  try {
    const res = await testPlanWebhook(record);
    if (res.data === true) {
      message.success('测试消息发送成功，请检查对应群消息');
    } else {
      message.error('发送失败，请检查 URL 和密钥');
    }
  } catch (e: any) {
    message.error(e?.msg || '发送失败，请检查 URL 和密钥');
  } finally {
    testLoading.value[id] = false;
  }
};

onMounted(() => {
  loadList();
});

// 首次进入由 onMounted 初始化；从其他页面切回时重新拉取，避免展示旧配置
let activatedBefore = false;
onActivated(async () => {
  if (!activatedBefore) {
    activatedBefore = true;
    return;
  }
  await loadList();
});
</script>

<style scoped lang="less">
.webhook-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.webhook-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: none !important;

  :deep(.ant-card-body) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    padding: 16px 20px 20px;
  }
}

.webhook-card-title {
  font-size: 16px;
  font-weight: 600;
}

.webhook-table-wrap {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #c9cdd4 transparent;
}

.webhook-name-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.webhook-name {
  color: #1d2129;
  font-weight: 500;
}

.webhook-url {
  font-size: 12px;
  color: #86909c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell-empty {
  color: #c9cdd4;
}

.form-field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #86909c;
}
</style>