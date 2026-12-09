<template>
  <div class="container" style="height: 100%">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.webhook']"/>
    <n-space vertical :size="12" style="width: 100%">
      <n-card title="Webhook 通知配置">
        <template #header-extra>
          <n-button v-permission="'auto:plan:webhook:create'" type="primary" @click="openEdit()">
            <template #icon>
              <n-icon :component="AddOutline"/>
            </template>
            新增配置
          </n-button>
        </template>

        <n-data-table
            row-key="id"
            :columns="columns"
            :data="webhookList"
            :loading="loading"
            :pagination="false"
        />
      </n-card>
    </n-space>

    <!-- 新增/编辑弹窗 -->
    <n-modal
        v-model:show="editVisible"
        preset="dialog"
        :title="editForm.id ? '编辑 Webhook 配置' : '新增 Webhook 配置'"
        positive-text="确定"
        negative-text="取消"
        @positive-click="handleEditBeforeOk"
    >
      <n-form
          ref="editFormRef"
          :model="editForm"
          label-placement="top"
          :rules="editRules"
      >
        <n-form-item path="name" label="配置名称" required>
          <n-input
              v-model:value="editForm.name"
              placeholder="如：钉钉-测试群"
          />
        </n-form-item>

        <n-form-item path="type" label="平台类型" required>
          <n-select v-model:value="editForm.type" :options="typeOptions" placeholder="请选择平台类型"/>
        </n-form-item>

        <n-form-item path="url" label="Webhook URL" required>
          <n-input
              v-model:value="editForm.url"
              placeholder="请输入 Webhook 地址"
          />
        </n-form-item>

        <n-form-item path="secret" label="签名密钥">
          <n-input
              v-model:value="editForm.secret"
              type="password"
              show-password-on="click"
              placeholder="开启加签安全设置时填写（选填）"
          />
        </n-form-item>

        <n-form-item path="notifyOnArray" label="触发时机" required>
          <n-checkbox-group v-model:value="editForm.notifyOnArray">
            <n-space>
              <n-checkbox value="SUCCESS" label="执行成功"/>
              <n-checkbox value="FAILURE" label="执行失败"/>
            </n-space>
          </n-checkbox-group>
        </n-form-item>

        <n-form-item
            v-if="editForm.type === 'DINGTALK' || editForm.type === 'WECHAT'"
            path="atMobiles"
            label="@指定人手机号"
        >
          <n-input
              v-model:value="editForm.atMobiles"
              placeholder="多个手机号用逗号分隔，如：13800138000,13900139000"
          />
        </n-form-item>

        <n-form-item path="enabled" label="是否启用">
          <n-switch v-model:value="editForm.enabled">
            <template #checked>启用</template>
            <template #unchecked>禁用</template>
          </n-switch>
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanWebhook' };
</script>

<script lang="ts" setup>
import { ref, onMounted, reactive, watch, h } from 'vue';
import { AddOutline } from '@vicons/ionicons5';
import { NButton, NPopconfirm, NSpace, NTag } from 'naive-ui';
import type { DataTableColumns, FormInst } from 'naive-ui';
import { useProjectStore } from '@/store';
import { Message } from '@/ui/compat/message';
import {
  listPlanWebhooks,
  savePlanWebhook,
  updatePlanWebhook,
  deletePlanWebhook,
  testPlanWebhook,
} from '@/api/MyApi/planWebhook';
import { PlanWebhook } from '@/types/domain/PlanWebhook';

type TagType = 'default' | 'primary' | 'info' | 'success' | 'warning' | 'error';

const projectStore = useProjectStore();
const loading = ref(false);
const webhookList = ref<PlanWebhook[]>([]);

const editVisible = ref(false);
const editFormRef = ref<FormInst | null>(null);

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
 * 平台类型颜色映射（naive tag type）
 */
const TYPE_TAG: Record<string, TagType> = {
  DINGTALK: 'info',
  WECHAT: 'success',
  FEISHU: 'warning',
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
const columns: DataTableColumns<PlanWebhook> = [
  { title: '配置名称', key: 'name' },
  {
    title: '平台类型', key: 'type',
    render(row) {
      return h(NTag, { type: TYPE_TAG[row.type as string] || 'default', size: 'small' },
          { default: () => typeLabelMap[row.type as string] || row.type });
    },
  },
  {
    title: 'Webhook URL', key: 'url',
    render(row) {
      return h('span', {
        title: row.url,
        style: 'max-width: 300px; display: inline-block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;',
      }, row.url);
    },
  },
  {
    title: '启用状态', key: 'enabled', width: 100,
    render(row) {
      return row.enabled
          ? h(NTag, { type: 'success', size: 'small' }, { default: () => '启用' })
          : h(NTag, { size: 'small' }, { default: () => '禁用' });
    },
  },
  {
    title: '操作', key: 'operations', width: 240,
    render(row) {
      return h(NSpace, { size: 8 }, {
        default: () => [
          h(NButton, { size: 'small', type: 'primary', secondary: true, onClick: () => handleTest(row) },
              { default: () => '测试' }),
          h(NButton, { size: 'small', type: 'primary', secondary: true, onClick: () => openEdit(row) },
              { default: () => '编辑' }),
          h(NPopconfirm, { onPositiveClick: () => handleDelete(row.id as number) }, {
            trigger: () =>
                h(NButton, { size: 'small', type: 'error', secondary: true }, { default: () => '删除' }),
            default: () => '确认删除该Webhook配置吗？',
          }),
        ],
      });
    },
  },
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
    Message.error('加载失败');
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
  editFormRef.value?.restoreValidation?.();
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
      Message.success(isEdit ? '更新成功' : '新增成功');
      await loadList();
      return true;
    }
    Message.error(res.data?.msg || '操作失败');
    return false;
  } catch (e: any) {
    Message.error(e?.response?.data?.msg || '操作失败');
    return false;
  }
};

/**
 * 删除配置
 */
const handleDelete = async (id: number) => {
  try {
    const res = await deletePlanWebhook(id);
    if (res.data && (res.data === true || res.data.data === true)) {
      Message.success('删除成功');
      await loadList();
    } else {
      Message.error('删除失败');
    }
  } catch (e: any) {
    Message.error(e?.response?.data?.msg || '删除失败');
  }
};

/**
 * 测试发送
 */
const handleTest = async (record: PlanWebhook) => {
  try {
    const res = await testPlanWebhook(record);
    if (res.data && (res.data === true || res.data.data === true)) {
      Message.success('测试消息发送成功，请检查对应群消息');
    } else {
      Message.error(res.data?.msg || '发送失败，请检查 URL 和密钥');
    }
  } catch (e: any) {
    Message.error(e?.response?.data?.msg || '发送失败，请检查 URL 和密钥');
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
  padding: 16px;
}
</style>
