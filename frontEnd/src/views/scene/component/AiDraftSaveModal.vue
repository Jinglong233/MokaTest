<template>
  <Modal
      :open="visible"
      title="保存为正式场景"
      :width="560"
      :mask-closable="!saving"
      :keyboard="!saving"
      @cancel="handleCancel"
  >
    <Alert
        :type="verifiedReady ? 'success' : 'warning'"
        show-icon
        style="margin-bottom: 16px"
        :message="alertTitle"
        :description="alertDescription"
    />

    <Form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <FormItem label="保存方式" name="saveMode">
        <RadioGroup v-model:value="form.saveMode" option-type="button" :disabled="saving">
          <Radio value="new">新建场景</Radio>
          <Radio value="append">追加到已有场景</Radio>
        </RadioGroup>
        <TypographyText type="secondary" class="aib-save-hint">
          {{ form.saveMode === 'new' ? '在指定目录创建一个独立的 UI 场景' : '将草稿步骤追加到目标场景已有步骤之后，不改动原有步骤' }}
        </TypographyText>
      </FormItem>

      <template v-if="form.saveMode === 'new'">
        <FormItem label="场景名称" name="sceneName">
          <Input v-model:value="form.sceneName" :maxlength="60" show-count placeholder="请输入场景名称" :disabled="saving" />
        </FormItem>
        <FormItem label="保存目录" name="parentId">
          <TreeSelect
              v-model:value="form.parentId"
              :tree-data="folderTreeData"
              :field-names="{ value: 'id', label: 'name', children: 'children' }"
              tree-default-expand-all
              placeholder="默认根目录"
              style="width: 100%"
              :disabled="saving"
          />
        </FormItem>
        <FormItem label="场景描述" name="description">
          <TextArea
              v-model:value="form.description"
              :maxlength="200"
              show-count
              :auto-size="{ minRows: 2, maxRows: 4 }"
              placeholder="可选，描述该场景覆盖的业务流程"
              :disabled="saving"
          />
        </FormItem>
      </template>
      <template v-else>
        <FormItem label="目标 UI 场景" name="targetSceneId">
          <Select
              v-model:value="form.targetSceneId"
              show-search
              placeholder="搜索并选择要追加步骤的 UI 场景"
              :filter-option="filterSceneOption"
              :disabled="saving"
              style="width: 100%"
          >
            <SelectOption v-for="s in uiSceneOptions" :key="s.id" :value="s.id">{{ s.name }}</SelectOption>
          </Select>
        </FormItem>
      </template>

      <FormItem style="margin-bottom: 8px">
        <Checkbox v-model:checked="form.syncElements" :disabled="saving">同步步骤内元素到元素库</Checkbox>
      </FormItem>
      <FormItem style="margin-bottom: 0">
        <Checkbox v-model:checked="form.skipVerify" :disabled="saving || verifiedReady">
          {{ skipVerifyLabel }}
        </Checkbox>
        <TypographyText type="secondary" class="aib-save-hint">
          {{ verifiedReady ? '草稿当前已通过验证，保存时本身就不会重复回放' : '仅建议在先存流程骨架、后续再手动调整时使用；跳过验证的脚本可能无法正常运行' }}
        </TypographyText>
      </FormItem>
    </Form>

    <template #footer>
      <Button :disabled="saving" @click="handleCancel">取消</Button>
      <Button type="primary" :loading="saving" :disabled="!canSubmit" @click="handleOk">
        {{ saving ? '正在验证并保存…' : '确认保存' }}
      </Button>
    </template>
  </Modal>
</template>

<script lang="ts" setup>
import {computed, reactive, ref, watch} from 'vue';
import {Alert, Button, Checkbox, Form, FormItem, Input, Modal, Radio, RadioGroup, Select, SelectOption, TextArea, TreeSelect, TypographyText} from 'antdv-next';
export interface AiDraftSaveFormValues {
  saveMode: 'new' | 'append';
  sceneName: string;
  parentId: number;
  targetSceneId?: number;
  description: string;
  syncElements: boolean;
  skipVerify: boolean;
}

const props = withDefaults(defineProps<{
  visible: boolean;
  defaultName?: string;
  defaultDescription?: string;
  stepCount?: number;
  verifiedReady?: boolean;
  saving?: boolean;
  defaultSaveMode?: 'new' | 'append';
  defaultParentId?: number;
  defaultTargetSceneId?: number;
  defaultSyncElements?: boolean;
  folderOptions?: any[];
  sceneTree?: any[];
  running?: boolean;
  defaultSkipVerify?: boolean;
  skipVerifyLabel?: string;
}>(), {
  defaultName: '',
  defaultDescription: '',
  stepCount: 0,
  verifiedReady: false,
  saving: false,
  defaultSaveMode: 'new',
  defaultParentId: 0,
  defaultTargetSceneId: undefined,
  defaultSyncElements: true,
  running: false,
  defaultSkipVerify: false,
  skipVerifyLabel: '强制保存（跳过保存前回放验证）',
});

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'confirm', values: AiDraftSaveFormValues): void;
}>();

const formRef = ref();
const form = reactive<AiDraftSaveFormValues>({
  saveMode: 'new',
  sceneName: '',
  parentId: 0,
  targetSceneId: undefined,
  description: '',
  syncElements: true,
  skipVerify: false,
});

const rules = computed<Record<string, any>>(() => ({
  sceneName: form.saveMode === 'new'
      ? [{required: true, whitespace: true, message: '请输入场景名称', trigger: 'blur'}] : [],
  targetSceneId: form.saveMode === 'append'
      ? [{required: true, message: '请选择目标场景', trigger: 'change'}] : [],
}));

const canSubmit = computed(() => !props.saving && !props.running && (props.stepCount || 0) > 0);
const verifiedReady = computed(() => !!props.verifiedReady);

const alertTitle = computed(() => {
  if (verifiedReady.value) return '草稿已通过平台引擎回放验证';
  if (form.skipVerify) return '已选择跳过验证，将直接保存草稿';
  return '保存前将自动执行平台引擎回放验证';
});

const alertDescription = computed(() => {
  if (verifiedReady.value) return undefined;
  if (form.skipVerify) return '已跳过保存前回放验证，草稿会按当前内容直接写入正式场景；请后续自行确认脚本可正常执行。';
  return '点击确认保存后会先跑 1 轮 Java 引擎回放验证（约数秒到数十秒），通过后才正式入库；若只想先保存流程骨架可勾选下方「强制保存」。';
});

watch(() => props.visible, (v) => {
  if (!v) return;
  form.saveMode = props.defaultSaveMode || 'new';
  form.sceneName = props.defaultName || '';
  form.parentId = Number(props.defaultParentId ?? 0);
  form.targetSceneId = props.defaultTargetSceneId;
  form.description = props.defaultDescription || '';
  form.syncElements = props.defaultSyncElements !== false;
  form.skipVerify = !!props.defaultSkipVerify;
  formRef.value?.clearValidate?.();
});

const folderTreeData = computed(() => [
  {
    id: 0,
    name: '根目录',
    children: (props.folderOptions || []).filter((n: any) => Number(n?.id) !== 0),
  },
]);

const uiSceneOptions = computed(() => {
  const out: { id: number; name: string }[] = [];
  const walk = (nodes: any[]) => {
    for (const n of nodes || []) {
      if (n.sceneType === 'SCENE' && n.sceneCategory !== 'API') out.push({id: Number(n.id), name: n.name});
      if (n.children?.length) walk(n.children);
    }
  };
  walk(props.sceneTree || []);
  return out;
});

const filterSceneOption = (input: string, option: any) => {
  const val = option?.value ?? option?.value?.value;
  const item = uiSceneOptions.value.find((s) => s.id === Number(val));
  return (item?.name || '').toLowerCase().includes(input.toLowerCase());
};

const handleCancel = () => {
  if (props.saving) return;
  emit('update:visible', false);
};

const handleOk = async () => {
  if (!canSubmit.value || !formRef.value) return;
  try {
    await formRef.value.validate();
  } catch {
    return;
  }
  emit('confirm', {
    saveMode: form.saveMode,
    sceneName: form.sceneName.trim(),
    parentId: Number(form.parentId ?? 0),
    targetSceneId: form.targetSceneId ? Number(form.targetSceneId) : undefined,
    description: form.description || '',
    syncElements: !!form.syncElements,
    skipVerify: !!form.skipVerify,
  });
};
</script>

<style scoped>
.aib-save-hint {
  display: block;
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.5;
}
</style>
