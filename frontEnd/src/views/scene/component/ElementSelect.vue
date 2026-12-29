<!--元素选择器-->
<template>
  <div class="element-select">
    <!--  定位来源单选：选哪个以哪个为准，两边数据都保留  -->
    <div class="locator-source-switch">
      <RadioGroup v-model:value="localElement.locatorSource" option-type="button" :disabled="disabled"
                  @change="updateParent">
        <Radio value="LIBRARY">库选元素</Radio>
        <Radio value="CUSTOM">自定义元素</Radio>
      </RadioGroup>
    </div>

    <!--  库选元素面板：左目录树 + 右元素列表  -->
    <div v-show="localElement.locatorSource !== 'CUSTOM'" class="element-picker">
          <!--    左侧目录树-->
          <div class="folder-pane">
            <Card class="element-tree-card">
              <Button type="text" style="width: 100%;padding: 0" @click="allElement()">
                <template #icon>
                  <icon-select-all/>
                </template>
                全部元素
              </Button>
              <div class="element-tree-scroll">
                <Tree :tree-data="folderTree"
                      :selected-keys="selectedFolder"
                      block-node
                      show-line
                      @select="selectFolder"
                      :fieldNames="{
                        key: 'id',
                        title: 'elementName',
                        children: 'children',
                      }"
                >
                  <template #switcherIcon>
                    <icon-folder style="font-size: 16px;"/>
                  </template>
                </Tree>
              </div>
            </Card>
          </div>
          <!--    右侧元素列表-->
          <div class="element-pane">
            <Card class="element-list-card">
              <!--        搜索-->
              <Input v-model:value="searchElementForm.elementName"
                     :disabled="disabled"
                     allow-clear
                     placeholder="搜索元素名称"
                     class="element-search-input"
                     @change="debounceSearch"
                     @press-enter="searchElement"
                     @clear="searchElement"/>
              <!--        元素列表：仅元素名，原生滚动条 -->
              <div class="element-list">
                <div v-if="elementList.length === 0" class="element-empty">
                  {{ searchElementForm.elementName ? '未搜索到匹配的元素' : '当前目录下暂无元素' }}
                </div>
                <div v-for="element in elementList"
                     :key="element.id"
                     class="element-item"
                     :class="{ 'is-selected': localElement.locator?.id === element.id, 'is-disabled': disabled }"
                     :title="localElement.locator?.id === element.id ? element.elementName + '（再次点击取消选择）' : element.elementName"
                     @click="handleElementItemClick(element)">
                  <span class="element-item-name">{{ element.elementName }}</span>
                </div>
              </div>
            </Card>
          </div>
        </div>

    <!--  自定义元素面板  -->
    <div v-show="localElement.locatorSource === 'CUSTOM'">
        <Form :model="localElement.customLocator" layout="vertical" :colon="false">
          <FormItem name="customLocator.locatorType" label="定位方式">
            <Select v-model:value="localElement.customLocator.locatorType" :options="locatorTypeSelectOptions"
                    @change="onCustomLocatorChange" :disabled="disabled" style="width: 100%"/>
          </FormItem>
          <FormItem name="customLocator.locatorValue" label="定位值">
            <Input v-model:value="localElement.customLocator.locatorValue" @change="onCustomLocatorChange"
                   :disabled="disabled"
                   :placeholder="localElement.customLocator?.locatorType === 'ROLE' ? '格式：角色::名称，如 button::登录' : '请输入定位值'"/>
          </FormItem>
        </Form>
        <Button style="width: 100%;" @click="userAddOrUpdateElement('新建', localElement.customLocator)"
                :disabled="disabled">
          添加到元素管理
        </Button>
    </div>

    <!--  当前生效定位链：仅库选元素时显示所选元素的只读定位链（有序）  -->
    <div v-if="localElement.locatorSource === 'LIBRARY' && effectiveLocatorChain.length > 0"
         class="effective-locator-chain">
      <div class="effective-chain-header">
        <span class="effective-label">{{ $t('scene.elementSelect.effectiveChain') }}</span>
        <span class="effective-chain-tip">{{ $t('scene.elementSelect.chainReadonlyTip') }}</span>
      </div>
      <div v-for="(item, idx) in effectiveLocatorChain" :key="idx" class="effective-chain-item">
        <span class="effective-chain-index">{{ idx + 1 }}</span>
        <Tag>{{ locatorTypeLabel(item.type) }}</Tag>
        <span class="effective-value" :title="item.value">{{ item.value }}</span>
        <Tooltip :title="$t('scene.elementSelect.copyValue')">
          <Button type="text" size="small" class="effective-copy" @click="copyChainValue(item.value)">
            <icon-copy/>
          </Button>
        </Tooltip>
      </div>
    </div>

    <!--添加元素对话框-->
    <Modal v-model:open="addOrUpdateElementVisible" title="新建元素" @cancel="handleElementCancel"
           @ok="handleElementOk">
      <Form ref="addElementFormRef" :model="addOrUpdateElementForm" :rules="addElementFormRules" :label-col="{ style: { width: '90px' } }">
        <FormItem name="parentId" label="所属目录" required>
          <TreeSelect
              :tree-data="folderTree"
              placeholder="元素所属目录"
              :fieldNames="{
                value: 'id',
                label: 'elementName',
                children: 'children',
              }"
              v-model:value="addOrUpdateElementForm.parentId"
              style="width: 100%"
          />
        </FormItem>
        <FormItem name="elementName" label="元素名称" required>
          <Input v-model:value="addOrUpdateElementForm.elementName"/>
        </FormItem>
        <FormItem name="locatorType" label="定位方式" required>
          <Select v-model:value="addOrUpdateElementForm.locatorType" :options="locatorTypeSelectOptions"
                  style="width: 100%"/>
        </FormItem>
        <FormItem name="locatorValue" label="定位值" required>
          <Input v-model:value="addOrUpdateElementForm.locatorValue"
                 :placeholder="addOrUpdateElementForm.locatorType === 'ROLE' ? '格式：角色::名称，如 button::登录' : '请输入定位值'"/>
        </FormItem>
        <FormItem name="description" label="元素描述">
          <TextArea v-model:value="addOrUpdateElementForm.description" allow-clear :maxlength="50" show-count
                    :auto-size="true"/>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import {IconFolder} from '@/ui/icons';
import {computed, onMounted, ref, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import { App, Button, Card, Form, FormItem, Input, Modal, Radio, RadioGroup, Select, Tag, TextArea, Tooltip, Tree } from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import {ElementVO} from "@/types/vo/ElementVO";
import {Element, LocatorChainItem} from "@/types/domain/Element";
import {LOCATOR_TYPE_OPTIONS} from "@/types/enum/element/ElementLocatorType";
import {
  add,
  getAllElementByProjectId,
  getElementById,
  getElementList,
  getElementListByFolderId,
  getFolderList,
  update
} from "@/api/MyApi/element";
import {ElementDTO} from "@/types/dto/ElementDTO";
import {useProjectStore} from "@/store";

interface Props {
  // 当前选择元素
  modelValue: ElementDTO
  // 只读模式（无步骤编辑权限或调试锁定时不允许修改元素选择/自定义定位）
  disabled?: boolean
}

const projectStore = useProjectStore();

const props = withDefaults(defineProps<Props>(), {
  modelValue: () => new ElementDTO(), // 使用创建新元素的函数
  disabled: false
});

interface Emits {
  (e: 'update:modelValue', value: ElementDTO): void

  (e: 'change', value: ElementDTO): void
}

const emit = defineEmits<Emits>()

const {t} = useI18n();
const { message } = App.useApp();

// 定位类型下拉选项
const locatorTypeOptions = LOCATOR_TYPE_OPTIONS;
const locatorTypeSelectOptions = computed(() =>
    locatorTypeOptions.map((o: any) => ({label: t(o.labelKey), value: o.value})));

// 定位类型展示文案
const locatorTypeLabel = (type?: string) => {
  const option = locatorTypeOptions.find((o) => o.value === type);
  return option ? t(option.labelKey) : (type || '');
};


// 创建本地副本，使用深度克隆避免引用问题
const localElement = ref<ElementDTO>(new ElementDTO())

// 监听 props 变化，更新本地数据（仅做数据同步，不触发接口请求）
watch(() => props.modelValue, (newVal) => {
  localElement.value = JSON.parse(JSON.stringify(newVal || new ElementDTO()))
  if (!localElement.value.locator) {
    localElement.value.locator = new Element();
  }
  if (!localElement.value.customLocator) {
    localElement.value.customLocator = new Element();
  }
  // 历史数据无来源标记：按「库选优先」规则推导展示来源（保存时会写入显式标记，语义不变）
  if (!localElement.value.locatorSource) {
    const locator = localElement.value.locator;
    localElement.value.locatorSource = (locator?.locatorType && locator?.locatorValue) ? 'LIBRARY' : 'CUSTOM';
  }
}, {deep: true, immediate: true})

// 仅在库选元素 id 变化时请求元素详情：校验元素是否已被从元素库删除，并刷新定位链展示
watch(() => props.modelValue?.locator?.id, async (elementId) => {
  if (!elementId) {
    return;
  }
  const result = await getElementById(elementId)
  // 等待期间用户可能已改选/取消，回包与当前选择不一致时不处理
  if (localElement.value.locator?.id !== elementId) {
    return;
  }
  if (result.data === null) {
    // 库元素已删除：降级为自定义定位（保留定位链快照，并回写父组件避免已删除的 id 落库）
    localElement.value.customLocator.locatorValue = localElement.value.locator.locatorValue;
    localElement.value.customLocator.locatorType = localElement.value.locator.locatorType;
    localElement.value.customLocator.locatorChain = localElement.value.locator.locatorChain;
    // 将此定位变为自定义
    localElement.value.locator = new Element();
    localElement.value.locatorSource = 'CUSTOM';
    message.warning({
      content: t('scene.elementSelect.deletedFallback'),
      duration: 2.5
    });
    updateParent();
  } else if (result.data?.locatorChain?.length) {
    // 刷新定位链快照用于只读展示（不回写父组件，不改变保存语义）
    localElement.value.locator.locatorChain = result.data.locatorChain;
  }
}, {immediate: true})

// 更新父组件数据
// 手动修改自定义主定位时，将定位链收敛为单元素链，避免旧的 locatorChain 覆盖新定位
const onCustomLocatorChange = () => {
  const custom = localElement.value.customLocator || (localElement.value.customLocator = new Element());
  const type = custom.locatorType ? String(custom.locatorType).trim() : '';
  const value = custom.locatorValue != null ? String(custom.locatorValue) : '';
  if (type && value.trim()) {
    custom.locatorChain = [{type: type.toUpperCase(), value}];
  } else {
    custom.locatorChain = [];
  }
  updateParent();
}

const updateParent = () => {
  emit('update:modelValue', JSON.parse(JSON.stringify(localElement.value)))
  emit('change', JSON.parse(JSON.stringify(localElement.value)))
}

// ==================== 当前生效定位链 ====================

// 当前生效定位链：优先取库元素的 locatorChain，为空时按主定位合成单元素链
const effectiveLocatorChain = computed<LocatorChainItem[]>(() => {
  const locator = localElement.value?.locator;
  if (!locator) return [];
  if (locator.locatorChain && locator.locatorChain.length > 0) {
    return locator.locatorChain;
  }
  if (locator.locatorType && locator.locatorValue) {
    return [{type: locator.locatorType.toUpperCase(), value: locator.locatorValue}];
  }
  return [];
});

// 复制链上某项的定位值
const copyChainValue = async (value?: string) => {
  if (!value) return;
  try {
    await navigator.clipboard.writeText(value);
    message.success({content: t('scene.elementSelect.copySuccess'), duration: 1});
  } catch (e) {
    message.warning({content: t('scene.elementSelect.copyFailed'), duration: 1500});
  }
};

// 选中库元素：两边数据都保留，只更新库选值（来源由顶部单选决定）
const handleElementItemClick = (element: Element) => {
  if (props.disabled) return;
  if (localElement.value.locator?.id === element.id) {
    // 点击已选中的元素，取消选择
    clearSelectElement();
    return;
  }
  localElement.value.locator = {...element};
  updateParent();
};

// 取消库元素选择：仅清空库选值，不影响自定义定位
const clearSelectElement = () => {
  if (props.disabled) return;
  localElement.value.locator = new Element();
  updateParent();
};

// 弹窗模式
const modalMode = ref('新建')

// 当前选择的目录（空数组 = 全部元素）
const selectedFolder = ref<string[]>([])

// 添加元素对话框开关
const addOrUpdateElementVisible = ref(false)

// 添加元素表单引用
const addElementFormRef = ref()

// 添加元素表单
const addOrUpdateElementForm = ref<Element>(new Element())

// 目录树列表
const folderTree = ref<ElementVO[]>([])

const sortFolderTree = (nodes: ElementVO[] = []): ElementVO[] =>
    [...nodes]
        .sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)))
        .map((node) => (node.children ? {...node, children: sortFolderTree(node.children)} : node));

const sortElements = (list: Element[] = []): Element[] =>
    [...list].sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)));

// 加载目录列表
const reloadFolderTree = async () => {
  const folderList = await getFolderList(String(projectStore.getProjectId ?? ''))
  folderTree.value = sortFolderTree(folderList.data || [])
}

// 加载元素列表
const reloadElementList = async (folderId: string) => {
  const projectId = String(projectStore.getProjectId ?? '');
  let elList
  if (folderId == null) {
    elList = await getElementListByFolderId({
      folderId: '0',
      projectId
    })
  } else {
    elList = await getElementListByFolderId({
      folderId: String(folderId),
      projectId
    })
  }
  elementList.value = sortElements(elList.data || [])
}

onMounted(async () => {
  // 获取目录列表
  await reloadFolderTree()

  // 获取元素列表
  await reloadElementList('0')
})

// 搜索元素表单
const searchElementForm = ref<any>({
  elementName: '',
  elementType: 'ELEMENT',
  parentId: null,
});

// 元素列表
const elementList = ref<Element[]>([])


// 取消添加元素
const handleElementCancel = () => {
  addOrUpdateElementVisible.value = false
  // 清除校验状态
  addElementFormRef.value.clearValidate()
  addOrUpdateElementForm.value = new Element();
}

// 点击添加/编辑元素
const userAddOrUpdateElement = (mode: string, element: Element | undefined) => {
  modalMode.value = mode
  addOrUpdateElementVisible.value = true

  if (element != null) {
    addOrUpdateElementForm.value = {...new Element(), ...element}
  } else {
    addOrUpdateElementForm.value = {...new Element(), elementType: 'ELEMENT'}
  }
  if (mode !== '编辑') {
    addOrUpdateElementForm.value.id = undefined
  }
}

// 添加元素表单校验
const addElementFormRules = {
  parentId: [
    {
      required: true,
      message: '请选择所属目录',
    },
  ],
  elementName: [
    {
      required: true,
      message: '请输入元素名称',
    },
  ],
  locatorType: [
    {
      required: true,
      message: '请选择定位方式',
    },
  ],
  locatorValue: [
    {
      required: true,
      message: '请输入定位值',
    },
  ]
}

// 确认添加元素
const handleElementOk = async () => {
  const ok = await handleElementBeforeOk();
  if (ok) {
    addOrUpdateElementVisible.value = false;
  }
}

const handleElementBeforeOk = async () => {
  try {
    await addElementFormRef.value?.validate()
  } catch (e) {
    return false
  }

  const form = addOrUpdateElementForm.value;
  const locatorType = String(form.locatorType || '').trim().toUpperCase();
  const locatorValue = String(form.locatorValue || '').trim();
  const chain = Array.isArray(form.locatorChain) ? form.locatorChain.map((c) => ({...c})) : [];
  if (chain.length > 0) {
    chain[0] = {...chain[0], type: locatorType, value: locatorValue};
  } else {
    chain.push({type: locatorType, value: locatorValue});
  }
  form.locatorType = locatorType;
  form.locatorValue = locatorValue;
  form.locatorChain = chain;

  let result: any
  if (form.id != null) {
    // id不为空代表是更新
    result = await update(form)
  } else { // 添加
    form.projectId = String(projectStore.getProjectId ?? '')
    form.elementType = 'ELEMENT'
    result = await add(form)
  }
  if (result.data === true) {
    message.success({
      content: `${modalMode.value}成功`,
      duration: 1000
    })
    // 新建成功后：刷新目标目录元素列表，并自动选中新元素（来源切到库选），流程闭环
    const folderId = form.parentId ?? '0';
    const listResult = await getElementListByFolderId({
      folderId: String(folderId),
      projectId: String(projectStore.getProjectId ?? '')
    });
    const folderElements = sortElements(listResult.data || []);
    elementList.value = folderElements;
    selectedFolder.value = [String(folderId)];
    const newElement = folderElements.find(
        (el: Element) => el.elementName === form.elementName
            && el.locatorValue === form.locatorValue
    );
    if (newElement) {
      // 自动选中：来源切到库选
      localElement.value.locator = {...newElement};
      localElement.value.locatorSource = 'LIBRARY';
      updateParent();
      message.success({
        content: '已自动选中新元素',
        duration: 1.5
      });
    }
  } else {
    message.error({
      content: result.msg,
      duration: 1000
    })
  }
  return true
}

// 点击选择目录：保留搜索词，在新目录范围内重新搜索
const selectFolder = async (data: any) => {
  selectedFolder.value = data
  if (searchElementForm.value.elementName && searchElementForm.value.elementName.trim() !== '') {
    await searchElement();
    return;
  }
  const result = await getElementListByFolderId({
    folderId: String(data[0]),
    projectId: String(projectStore.getProjectId ?? '')
  })
  elementList.value = sortElements(result.data || [])
}

// 获取全部元素：保留搜索词，按全部范围重新搜索
const allElement = async () => {
  // 清空当前选择的目录
  selectedFolder.value = []
  if (searchElementForm.value.elementName && searchElementForm.value.elementName.trim() !== '') {
    await searchElement();
    return;
  }
  let axiosResponse = await getAllElementByProjectId(String(projectStore.getProjectId ?? ''))
  elementList.value = sortElements(axiosResponse.data || [])
}

const searchElement = async () => {
  searchElementForm.value.elementType = "ELEMENT";

  // 判断是否是全部元素
  if (selectedFolder.value.length === 0) {
    searchElementForm.value.parentId = null;
  } else {
    searchElementForm.value.parentId = selectedFolder.value[0];
  }
  // 进行搜索
  const result = await getElementList(searchElementForm.value);
  elementList.value = sortElements(result.data || []);
}

// 输入即时搜索（300ms 防抖）
let searchTimer: any = null;
const debounceSearch = () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    searchElement();
  }, 300);
};


</script>

<style scoped>
.element-select {
  width: 100%;
}

/* 定位来源单选：两种来源统一使用主色选中态 */
.locator-source-switch {
  margin-bottom: 12px;
}

/* 左目录树 + 右元素列表两栏布局 */
.element-picker {
  display: flex;
  gap: 12px;
  height: 340px;
  width: 100%;
  margin-bottom: 12px;
}

.folder-pane {
  width: 180px;
  flex-shrink: 0;
  height: 100%;
}

.element-pane {
  flex: 1;
  min-width: 0;
  height: 100%;
}

.element-tree-card {
  height: 100%;
  margin: 0;
  padding: 0;
}

.element-tree-card :deep(.ant-card-body) {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 8px;
}

/* 目录树滚动区：原生滚动条 */
.element-tree-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.element-list-card {
  height: 100%;
  position: relative;
}

.element-list-card :deep(.ant-card-body) {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 8px;
}

.element-search-input {
  flex-shrink: 0;
  margin-bottom: 8px;
}

/* 元素列表：剩余高度 + 原生滚动条 */
.element-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 2px;
  box-sizing: border-box;
}

.element-empty {
  padding: 32px 0;
  text-align: center;
  color: var(--ant-color-text-tertiary);
  font-size: 13px;
}

/* 元素列表项：仅元素名 */
.element-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 8px;
  border-radius: var(--ant-border-radius);
  cursor: pointer;
  border: 1px solid transparent;
}

.element-item:hover {
  background-color: var(--ant-color-fill-tertiary);
}

.element-item.is-selected {
  border-color: var(--ant-color-primary);
  background-color: var(--ant-color-primary-bg);
}

.element-item.is-disabled {
  cursor: not-allowed;
}

.element-item-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: var(--ant-color-text);
}

/* 表单校验错误态不应传导给组件内部输入控件（搜索框、自定义定位输入等），
   错误文案由外层 form-item 统一展示 */
.element-select :deep(.ant-input-status-error),
.element-select :deep(.ant-input-affix-wrapper-status-error),
.element-select :deep(.ant-select-status-error .ant-select-selector) {
  border-color: var(--ant-color-border);
  background-color: var(--ant-color-bg-container);
  box-shadow: none;
}

/* 当前生效定位链（只读） */
.effective-locator-chain {
  padding: 6px 8px;
  border: 1px dashed var(--ant-color-border);
  border-radius: var(--ant-border-radius);
  background-color: var(--ant-color-fill-quaternary);
  min-width: 0;
}

.effective-chain-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.effective-chain-tip {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

.effective-chain-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 2px 0;
}

.effective-chain-index {
  flex-shrink: 0;
  width: 16px;
  text-align: center;
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

.effective-label {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}

.effective-value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--ant-color-text);
}

.effective-copy {
  flex-shrink: 0;
  padding: 0 2px;
}
</style>
