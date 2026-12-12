<template>
  <div class="container" style="height: 100%">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.webhook']"/>
    <Space direction="vertical" :size="8" style="width: 100%; display: flex">
      <Card title="Webhook 通知配置">
        <template #extra>
          <Button type="primary" @click="openEdit()">
            <template #icon>
              <AddOutline/>
            </template>
            新增配置
          </Button>
        </template>

        <Table
            row-key="id"
            :columns="columns"
            :data-source="webhookList"
            :loading="loading"
            :pagination="false"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'type'">
              <Tag :color="TYPE_TAG[record.type] || 'default'">
                {{ typeLabelMap[record.type] || record.type }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'url'">
              <span
                :title="record.url"
                style="max-width: 300px; display: inline-block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;"
              >{{ record.url }}</span>
            </template>
            <template v-else-if="column.key === 'enabled'">
              <Tag v-if="record.enabled" color="green">启用</Tag>
              <Tag v-else>禁用</Tag>
            </template>
            <template v-else-if="column.key === 'operations'">
              <Space :size="8">
                <Button size="small" type="primary" @click="handleTest(record)">测试</Button>
                <Button size="small" type="primary" @click="openEdit(record)">编辑</Button>
                <Popconfirm title="确认删除该Webhook配置吗？" @confirm="handleDelete(record.id as number)">
                  <Button size="small" danger>删除</Button>
                </Popconfirm>
              </Space>
            </template>
          </template>
        </Table>
      </Card>
    </Space>

    <!-- 新增/编辑弹窗 -->
    <Modal
        v-model:open="editVisible"
        :title="editForm.id ? '编辑 Webhook 配置' : '新增 Webhook 配置'"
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
              placeholder="请输入 Webhook 地址"
          />
        </FormItem>

        <FormItem name="secret" label="签名密钥">
          <InputPassword
              v-model:value="editForm.secret"
              placeholder="开启加签安全设置时填写（选填）"
          />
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
import { ref, onMounted, reactive, watch } from 'vue';
import { AddOutline } from '@vicons/ionicons5';
import { App, Button, Card, Checkbox, CheckboxGroup, Form, FormItem, Input, InputPassword, Modal, Popconfirm, Select, Space, Switch, Table, Tag } from 'antdv-next';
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

/**
 * 表格列定义
 */
const columns = [
  { title: '配置名称', key: 'name' },
  { title: '平台类型', key: 'type' },
  { title: 'Webhook URL', key: 'url' },
  { title: '启用状态', key: 'enabled', width: 100 },
  { title: '操作', key: 'operations', width: 240 },
];

/**
 * 表单校验规则
 */
const editRules = {
  name: [{ required: true, message: '配置名称不能为空', trigger: ['input', 'blur'] }],
  type: [{ required: true, message: '请选择平台类型', trigger: ['change', 'blur'] }],
  url: [
    { required: true, message: 'Webhook URL 不能为空', trigger: ['input', 'blur'] },
    {
      validator: (_rule: any, value: string) => {
        if (value && !value.startsWith('http')) {
          return new Error('URL 必须以 http 或 https 开头');
        }
        return true;
      },
      trigger: ['input', 'blur'],
    },
  ],
  notifyOnArray: [{ required: true, message: '请至少选择一种触发时机', trigger: ['change', 'blur'] }],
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

  // 构造提交对象
  const payload: PlanWebhook = {
    id: editForm.id,
    projectId: editForm.projectId || projectStore.getProjectId,
    name: editForm.name,
    enabled: editForm.enabled,
    type: editForm.type,
    url: editForm.url.trim(),
    secret: editForm.secret?.trim() || undefined,
    // notifyOnArray 转为逗号分隔字符串
    notifyOn: editForm.notifyOnArray.join(','),
    atMobiles: editForm.atMobiles?.trim() || undefined,
  };

  try {
    const isEdit = !!editForm.id;
    const res = isEdit
        ? await updatePlanWebhook(payload)
        : await savePlanWebhook(payload);

    if (res.data && (res.data === true || res.data.data === true)) {
      message.success(isEdit ? '更新成功' : '新增成功');
      await loadList();
      return true;
    }
    message.error(res.data?.msg || '操作失败');
    return false;
  } catch (e: any) {
    message.error(e?.response?.data?.msg || '操作失败');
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
 * 删除配置
 */
const handleDelete = async (id: number) => {
  try {
    const res = await deletePlanWebhook(id);
    if (res.data && (res.data === true || res.data.data === true)) {
      message.success('删除成功');
      await loadList();
    } else {
      message.error('删除失败');
    }
  } catch (e: any) {
    message.error(e?.response?.data?.msg || '删除失败');
  }
};

/**
 * 测试发送
 */
const handleTest = async (record: PlanWebhook) => {
  try {
    const res = await testPlanWebhook(record);
    if (res.data && (res.data === true || res.data.data === true)) {
      message.success('测试消息发送成功，请检查对应群消息');
    } else {
      message.error(res.data?.msg || '发送失败，请检查 URL 和密钥');
    }
  } catch (e: any) {
    message.error(e?.response?.data?.msg || '发送失败，请检查 URL 和密钥');
  }
};

/**
 * 监听 notifyOnArray 变化，确保至少保留一个选项
 * 若全部取消，自动重置为默认值，避免提交空数组
 */
watch(
    () => editForm.notifyOnArray,
    (val) => {
      if (!val || val.length === 0) {
        editForm.notifyOnArray = ['SUCCESS', 'FAILURE'];
      }
    }
);

onMounted(() => {
  loadList();
});
</script>

<style scoped>
.container {
  padding: 0 20px 20px;
}
</style>
