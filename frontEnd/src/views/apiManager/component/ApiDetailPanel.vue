<template>
  <div class="api-debug-panel">
    <!-- 外层 Tab：调试 | 用例列表（SQL 接口无用例列表，仅剩一个 Tab，隐藏 Tab 条直接展示内容） -->
    <Tabs v-model:activeKey="outerActiveTab" class="outer-tabs" size="small" :class="{ 'sql-single-tab': isSqlMode }">
      <TabPane key="debug" :tab="$t('api.detail.tabDebug')">
        <ApiDebugForm
            ref="apiDebugFormRef"
            v-model="localFormData"
            mode="interface"
            :disabled="!hasApiUpdatePermission"
            @update:model-value="(val) => emit('update:modelValue', val)"
            @change="handleFormChange"
            @save="emit('save')"
            @send="(data) => emit('send', data)"
            @save-and-debug="(data) => emit('saveAndDebug', data)"
            @save-as-case="(data) => emit('saveAsCase', data)"
        />
      </TabPane>
      <TabPane v-if="!isSqlMode" key="caseList" :tab="$t('api.detail.tabCaseList')">
        <ApiCaseList
            ref="apiCaseListRef"
            :source-id="localFormData.id"
            @edit-case="handleEditCase"
        >
          <template #actions>
            <Button
                v-if="hasApiCreatePermission && localFormData.id"
                @click="aiModalRef?.open()"
            >
              <template #icon><icon-robot/></template>
              {{ $t('api.detail.aiGenerateCase') }}
            </Button>
          </template>
        </ApiCaseList>
      </TabPane>
    </Tabs>

    <!-- AI 生成用例弹窗（聊天式） -->
    <AiGenerateChatModal
        ref="aiModalRef"
        scene="apiCase"
        :entity-id="localFormData.id || 0"
        @adopted="apiCaseListRef?.refreshCases?.()"
    />

    <!-- 用例编辑抽屉：布局与「调试」页签一致（上表单占满剩余高度，下响应区固定 320px） -->
    <Drawer
        v-model:open="caseDrawerVisible"
        :size="1100"
        :title="$t('api.detail.editCase')"
        destroy-on-hidden
        :styles="{ body: { padding: '8px 12px 12px', display: 'flex', flexDirection: 'column', overflow: 'hidden' } }"
    >
      <Spin
          class="case-drawer-spin"
          :spinning="caseDebugLoading"
          :description="$t('api.detail.debugging')"
      >
        <div class="case-drawer-content">
          <div class="case-form-region">
            <ApiDebugForm
                ref="caseDebugFormRef"
                v-model="editingCaseData"
                mode="case"
                :disabled="!hasApiUpdatePermission"
                @change="caseHasChanges = $event"
                @save="handleCaseSave"
                @send="handleCaseSend"
            />
          </div>
          <div class="case-debug-result-wrapper">
            <ApiDebugResult v-if="caseDebugResult" :debug-result="caseDebugResult"/>
            <Empty v-else :description="$t('api.detail.debugResultHint')"/>
          </div>
        </div>
      </Spin>
    </Drawer>
  </div>
</template>

<script setup lang="ts">
import {computed, nextTick, ref, watch} from 'vue';
import ApiDebugForm from './ApiDebugForm.vue';
import ApiCaseList from './ApiCaseList.vue';
import ApiDebugResult from './ApiDebugResult.vue';
import AiGenerateChatModal from '@/components/ai-generate/AiGenerateChatModal.vue';
import {ApiRequest} from '@/types/domain/api/ApiRequest';
import {AddApiInterfaceDTO} from '@/types/domain/api/dto/AddApiInterfaceDTO';
import {ApiNodeType} from '@/types/domain/api/apiEnum/ApiNodeType';
import {ApiType} from '@/types/domain/api/apiEnum/ApiType';
import {App, Button, Drawer, Empty, Spin, TabPane, Tabs} from 'antdv-next';
import {saveApi, debugByConfig} from '@/api/MyApi/apiInterface';
import {useProjectStore} from '@/store';
import useTeamStore from '@/store/modules/team';
import usePermission from '@/hooks/permission';
import {useI18n} from 'vue-i18n';

const {t} = useI18n();
const {message} = App.useApp();

const permission = usePermission();
const hasApiUpdatePermission = computed(() => permission.hasPermission('auto:api:update'));
const hasApiCreatePermission = computed(() => permission.hasPermission('auto:api:create'));
const aiModalRef = ref<any>(null);
const isSqlMode = computed(() => localFormData.value.apiType === ApiType.SQL);

const props = defineProps<{
  modelValue?: ApiRequest;
}>();

const emit = defineEmits<{
  (e: 'update:modelValue', value: ApiRequest): void;
  (e: 'change', hasChanges: boolean): void;
  (e: 'save'): void;
  (e: 'send', value: AddApiInterfaceDTO): void;
  (e: 'saveAndDebug', value: AddApiInterfaceDTO): void;
  (e: 'saveAsCase', value: AddApiInterfaceDTO): void;
  (e: 'outerTabChange', tab: string): void;
}>();

const localFormData = ref<AddApiInterfaceDTO>(
    new AddApiInterfaceDTO(ApiNodeType.INTERFACE)
);

// 用例编辑抽屉
const caseDrawerVisible = ref(false);
const editingCaseData = ref<AddApiInterfaceDTO>(new AddApiInterfaceDTO(ApiNodeType.INTERFACE));
const caseHasChanges = ref(false);
const caseDebugResult = ref<any>(null);
const caseDebugLoading = ref(false);
const apiDebugFormRef = ref();
const caseDebugFormRef = ref();
const apiCaseListRef = ref();

const outerActiveTab = ref('debug');

const teamStore = useTeamStore();

// 处理 ApiDebugForm 数据变化：同步最新数据到 localFormData 和父组件
const handleFormChange = (hasChange: boolean) => {
  const currentData = apiDebugFormRef.value?.getCurrentData?.();
  if (currentData) {
    localFormData.value = JSON.parse(JSON.stringify(currentData));
    emit('update:modelValue', currentData);
  }
  emit('change', hasChange);
};

// 初始化数据
const initData = (data: ApiRequest) => {
  if (data) {
    localFormData.value = JSON.parse(JSON.stringify(data));
  }
};

watch(
    () => props.modelValue,
    (newVal) => {
      if (newVal) {
        initData(newVal);
      }
    },
    { immediate: true }
);

// 切换到用例列表时自动刷新
watch(
    () => outerActiveTab.value,
    (tab) => {
      emit('outerTabChange', tab);
      if (tab === 'caseList') {
        nextTick(() => {
          apiCaseListRef.value?.refreshCases();
        });
      }
    }
);

// SQL 接口没有用例列表 Tab：切到 SQL 接口时强制回「调试」页签，避免停留在已隐藏的 Tab 上导致内容空白
watch(isSqlMode, (isSql) => {
  if (isSql && outerActiveTab.value !== 'debug') {
    outerActiveTab.value = 'debug';
  }
});

// 打开用例编辑抽屉
const handleEditCase = (caseData: ApiRequest) => {
  editingCaseData.value = JSON.parse(JSON.stringify(caseData));
  caseHasChanges.value = false;
  caseDebugResult.value = null;
  caseDrawerVisible.value = true;
};

// 保存用例
const handleCaseSave = async () => {
  const saveData = caseDebugFormRef.value?.getCurrentData();
  if (!saveData) return;

  saveData.projectId = useProjectStore().getProjectId ?? undefined;
  saveData.teamId = teamStore.getTeamId ?? undefined;

  const res = await saveApi(saveData);
  if (res.code === 200) {
    message.success({ content: t('api.detail.saveCaseSuccess'), duration: 2 });
    // 刷新用例列表
    apiCaseListRef.value?.refreshCases();
    // 关闭抽屉
    caseDrawerVisible.value = false;
  } else {
    message.error({ content: res.msg || t('api.detail.saveCaseFailed'), duration: 2 });
  }
};

// 发送用例（调试用例，不保存）
const handleCaseSend = async (data: AddApiInterfaceDTO) => {
  caseDebugLoading.value = true;
  try {
    const res = await debugByConfig(data);
    if (res.code === 200 && res.data) {
      caseDebugResult.value = res.data;
      if (res.data.status === 'success') {
        message.success({ content: t('api.common.debugSuccess'), duration: 2 });
      } else {
        message.error({ content: res.data.errorMessage || t('api.common.debugFailed'), duration: 2 });
      }
    } else {
      message.error({ content: res.msg || res.data?.errorMessage || t('api.common.debugFailed'), duration: 2 });
    }
  } catch (e: any) {
    if (e?.data && typeof e.data === 'object' && 'status' in e.data) {
      caseDebugResult.value = e.data;
    }
    message.error({ content: e?.msg || e?.data?.errorMessage || t('api.common.debugError'), duration: 2 });
  } finally {
    caseDebugLoading.value = false;
  }
};

defineExpose({
  getCurrentData: () => apiDebugFormRef.value?.getCurrentData(),
  resetChanges: () => apiDebugFormRef.value?.resetChanges(),
  saveData: () => apiDebugFormRef.value?.saveData(),
  hasUnsavedChanges: () => apiDebugFormRef.value?.hasUnsavedChanges?.() ?? false,
  refreshCases: () => apiCaseListRef.value?.refreshCases?.(),
});
</script>

<style scoped>
.api-debug-panel {
  padding: 8px;
  background: #fff;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

/* 外层 Tab 占满剩余空间 */
.outer-tabs {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.outer-tabs :deep(.ant-tabs-nav) {
  flex-shrink: 0;
  margin-bottom: 4px;
}

/* SQL 接口只有一个 Tab（用例列表不适用），隐藏外层 Tab 条，内容区自动占满。
   注意必须用 > 只匹配外层直接子级的 nav：内层 ApiDebugForm 里还有一排 Tab（数据库/关联提取/断言），
   用后代选择器会把它们一起隐藏 */
.outer-tabs.sql-single-tab :deep(> .ant-tabs-nav) {
  display: none;
}

.outer-tabs :deep(.ant-tabs-body-holder) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.outer-tabs :deep(.ant-tabs-body) {
  height: 100%;
  overflow: hidden;
}

.outer-tabs :deep(.ant-tabs-content) {
  height: 100%;
  overflow: hidden;
  padding: 0;
}

/* 用例编辑抽屉内容：与「调试」页签一致的高度链，任何一层都不允许内容裁切 */
.case-drawer-spin {
  flex: 1;
  min-height: 0;
}

.case-drawer-spin :deep(.ant-spin-container) {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.case-drawer-content {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.case-form-region {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

/* 响应区：与调试页签的默认响应高度一致，固定像素保证 Monaco 等需要确定高度的内容正常渲染 */
.case-debug-result-wrapper {
  flex: 0 0 auto;
  height: 320px;
  overflow: hidden;
  margin-top: 8px;
  padding: 8px 12px;
  background: #fff;
  border-top: 1px solid var(--ant-color-border-secondary);
}
</style>
