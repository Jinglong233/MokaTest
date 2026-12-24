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
                @click="outerActiveTab = 'aiGenerate'"
            >
              <template #icon><icon-robot/></template>
              {{ $t('api.detail.aiGenerateCase') }}
            </Button>
          </template>
        </ApiCaseList>
      </TabPane>
      <TabPane v-if="!isSqlMode" key="aiGenerate" :tab="$t('api.detail.aiGenerateCase')">
        <div class="ai-gen-tab-wrap">
          <ApiCaseTypeGenPanel
              :key="localFormData.id || 0"
              :api-id="localFormData.id || 0"
              :api-label="aiEntityLabel"
              :api-base="localFormData"
              :api-method="localFormData.requestMethod"
              @close="outerActiveTab = 'caseList'"
              @adopted="apiCaseListRef?.refreshCases?.()"
          />
        </div>
      </TabPane>
    </Tabs>

    <!-- 用例编辑抽屉（共享组件，与 AI 草稿编辑复用同一个抽屉组件） -->
    <ApiCaseEditDrawer
        ref="caseEditDrawerRef"
        :disabled="!hasApiUpdatePermission"
        @saved="handleCaseDrawerSaved"
    />

  </div>
</template>

<script setup lang="ts">
import {computed, nextTick, ref, watch} from 'vue';
import ApiDebugForm from './ApiDebugForm.vue';
import ApiCaseList from './ApiCaseList.vue';
import ApiCaseEditDrawer from './ApiCaseEditDrawer.vue';
import ApiCaseTypeGenPanel from '@/components/ai-generate/ApiCaseTypeGenPanel.vue';
import {ApiRequest} from '@/types/domain/api/ApiRequest';
import {AddApiInterfaceDTO} from '@/types/domain/api/dto/AddApiInterfaceDTO';
import {ApiNodeType} from '@/types/domain/api/apiEnum/ApiNodeType';
import {ApiType} from '@/types/domain/api/apiEnum/ApiType';
import {Button, TabPane, Tabs} from 'antdv-next';
import usePermission from '@/hooks/permission';
import {useI18n} from 'vue-i18n';

const {t} = useI18n();

const permission = usePermission();
const hasApiUpdatePermission = computed(() => permission.hasPermission('auto:api:update'));
const hasApiCreatePermission = computed(() => permission.hasPermission('auto:api:create'));
const isSqlMode = computed(() => localFormData.value.apiType === ApiType.SQL);
const aiEntityLabel = computed(() => {
  const data: any = localFormData.value;
  return [data?.requestMethod, data?.apiName].filter(Boolean).join(' ');
});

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

// 用例编辑抽屉（共享组件实例）
const caseEditDrawerRef = ref();
const apiDebugFormRef = ref();
const caseDebugFormRef = ref();
const apiCaseListRef = ref();

const outerActiveTab = ref('debug');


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

// 打开用例编辑抽屉（复用共享抽屉组件）
const handleEditCase = (caseData: ApiRequest) => {
  caseEditDrawerRef.value?.openCase(caseData);
};

const handleCaseDrawerSaved = () => {
  apiCaseListRef.value?.refreshCases?.();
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

.outer-tabs :deep(.ant-tabs-tabpane) {
  height: 100%;
}

.ai-gen-tab-wrap {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
</style>
