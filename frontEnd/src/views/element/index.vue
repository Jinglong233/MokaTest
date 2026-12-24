<template>
  <div class="element-page">
    <Breadcrumb :items="['menu.uiAutomation', 'menu.uiAutomation.elementList']" />
    <div class="element-main-row">
      <!--    左侧目录树-->
      <div class="element-col element-side-col" :style="sideColStyle">
        <Card class="element-card element-folder-card">
          <div class="element-tree-search-wrap">
            <InputSearch
                class="element-tree-search"
                v-model:value="searchKey"
            />
          </div>
          <SpaceCompact block class="element-tree-actions">
            <Tooltip title="新建目录">
              <Button style="flex: 1" @click="userAddOrUpdateFolder('新建')">
                <template #icon>
                  <icon-folder-add/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip title="新建元素">
              <Button style="flex: 1" @click="userAddOrUpdateElement('新建')">
                <template #icon>
                  <icon-file/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip title="显示全部元素">
              <Button style="flex: 1" @click="allElement()">
                <template #icon>
                  <icon-select-all/>
                </template>
              </Button>
            </Tooltip>
            <Tooltip :title="isExpandAll ? '展开全部目录' : '折叠全部目录'">
              <Button style="flex: 1" @click="handleFolderTreeExpand">
                <template #icon>
                  <icon-menu-fold v-if="isExpandAll"/>
                  <icon-menu-unfold v-if="!isExpandAll"/>
                </template>
              </Button>
            </Tooltip>
          </SpaceCompact>
          <div class="element-tree-scroll-wrapper">
            <div class="element-tree-scroll-inner">
              <Tree :tree-data="treeData"
                      style="margin-top: 4px"
                      :selected-keys="[selectedFolder]"
                      :expanded-keys="expandedKeys"
                      block-node
                      :draggable="draggableConfig"
                      @drop="onDrop"
                      @select="selectFolder"
                      @update:expanded-keys="(keys) => (expandedKeys = keys)"
                      :fieldNames="{
                key: 'id',
                title: 'elementName',
                }"
              >
                <template #switcherIcon>
                  <icon-folder style="font-size: 16px;"/>
                </template>
                <template #titleRender="node">
                  <Tooltip :title="node.elementName" placement="top">
                    <div class="element-node-title-wrap">
                      <icon-folder v-if="!node.children?.length" class="element-node-leaf-icon"/>
                      <span class="element-node-title">{{ node.elementName }}</span>
                    </div>
                  </Tooltip>
                  <span class="node-extra-actions" v-if="node.id !== '0'">
                    <Dropdown :trigger="['click']" placement="bottomLeft" :menu="{ items: folderMenuItems(node) }" @menu-click="(info) => handleFolderMenuClick(info.key, node)">
                      <Button type="text" size="small" class="node-extra-btn" @click.stop>
                        <template #icon>
                          <icon-more class="node-extra-icon"/>
                        </template>
                      </Button>
                    </Dropdown>
                  </span>
                </template>
              </Tree>
            </div>
          </div>
        </Card>
      </div>
      <div
          class="element-main-resizer"
          :class="{ 'is-collapsed': isSidebarCollapsed }"
          @mousedown="startResizeSidebar"
      >
        <div v-if="isSidebarCollapsed" class="sidebar-expand-btn">
          <icon-right class="sidebar-expand-icon"/>
        </div>
        <span v-else class="resizer-line"/>
      </div>
      <!--    中间元素列表-->
      <div class="element-col element-right-col">
        <Card class="element-card element-list-card">
          <!--        顶部元素操作-->
          <Row :wrap="true" :gutter="[16, 12]" align="middle" class="filter-grid" style="margin: 0 0 16px;">
            <Col flex="280px">
              <div class="filter-field">
                <label class="filter-label">元素名称</label>
                <Input v-model:value="searchElementForm.elementName" placeholder="输入元素名称"/>
              </div>
            </Col>
            <Col flex="280px">
              <div class="filter-field">
                <label class="filter-label">定位类型</label>
                <Select v-model:value="searchElementForm.locatorType" placeholder="输入定位类型" allow-clear :options="locatorTypeSelectOptions">
                </Select>
              </div>
            </Col>
            <Col flex="auto">
              <div class="filter-actions">
                <Button type="primary" @click="searchElementList">搜索</Button>
                <Button type="dashed" @click="resetElementList">重置</Button>
              </div>
            </Col>
            <Col flex="none">
              <div class="filter-right-actions">
                <Button type="primary" @click="userAddOrUpdateElement('新建')">
                  <template #icon>
                    <icon-plus/>
                  </template>
                  新建元素
                </Button>
                <Dropdown :trigger="['click']" :menu="{ items: batchMenuItems }" @menu-click="(info) => info.key === 'batchDelete' && handleBatchDelete()">
                  <Button type="primary"> 批量操作</Button>
                </Dropdown>
              </div>
            </Col>
          </Row>
          <Table row-key="id" :columns="elementColumns" :data-source="elementList"
                   :row-selection="elementRowSelection"
                   :bordered="true"
                   :pagination="false">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'operation'">
                <Button style="color: #00b42a; border-color: #00b42a" @click="userAddOrUpdateElement('编辑',record)">
                  <template #icon>
                    <IconEdit/>
                  </template>
                </Button>
                <Divider type="vertical"/>
                <Button danger @click="handleElementDelete(record.id)">
                  <template #icon>
                    <IconDelete/>
                  </template>
                </Button>
              </template>
            </template>
          </Table>

          <Pagination class="element-pagination" :total="pagination.total"
                        size="small"
                        :show-total="showTotalText"
                        show-size-changer
                        @show-size-change="(_, size) => pageSizeChange(size)"
                        @change="pageNumberChange"/>
        </Card>
      </div>
    </div>

    <!--添加/编辑 目录对话框-->
    <Modal v-model:open="addFolderVisible" :title="`${modalMode}目录`" @cancel="handleCancel"
             @ok="handleFolderBeforeOk">
      <Form ref="addFormRef" :model="addOrUpdateFolderForm" :rules="addFormRules" :label-col="{ style: { width: '90px' } }">
        <FormItem name="parentId" label="父目录" required>
          <TreeSelect
              :tree-data="selectableTreeNode"
              v-model:value="addOrUpdateFolderForm.parentId"
              placeholder="选择父目录"
              :fieldNames="{
                value: 'id',
                label: 'elementName',
                children: 'children',
            }"
          >
            <template #treeTitleRender="node">
              <icon-folder style="margin-right: 4px"/>{{ node.elementName }}
            </template>
          </TreeSelect>
        </FormItem>
        <FormItem name="elementName" label="目录名称" required>
          <Input v-model:value="addOrUpdateFolderForm.elementName"/>
        </FormItem>
      </Form>
    </Modal>

        <!--添加元素对话框-->
    <Modal v-model:open="addOrUpdateElementVisible" :title="`${modalMode}元素`" @cancel="handleElementCancel"
           :width="680" :style="{ maxWidth: 'calc(100vw - 32px)' }"
           :styles="{ body: { maxHeight: 'calc(100vh - 200px)', overflowY: 'auto', overflowX: 'hidden' } }"
           @ok="handleElementBeforeOk">
      <Form ref="addElementFormRef" :model="addOrUpdateElementForm" :rules="addElementFormRules"
            :label-col="{ style: { width: '84px' } }" class="element-edit-form">
        <FormItem name="parentId" label="所属目录" required>
          <TreeSelect
              :tree-data="folderTree"
              placeholder="元素所属目录"
              style="width: 100%"
              :fieldNames="{
                value: 'id',
                label: 'elementName',
                children: 'children',
            }"
              v-model:value="addOrUpdateElementForm.parentId"
          >
            <template #treeTitleRender="node">
              <icon-folder style="margin-right: 4px"/>{{ node.elementName }}
            </template>
          </TreeSelect>
        </FormItem>
        <FormItem name="elementName" label="元素名称" required>
          <Input v-model:value="addOrUpdateElementForm.elementName" style="width: 100%"/>
        </FormItem>
        <FormItem :label="$t('element.form.locatorChain')" required>
          <div class="locator-chain-editor">
            <div class="locator-chain-tip">
              <icon-info-circle-fill class="locator-chain-tip-icon"/>
              <span>{{ $t('element.form.chainTip') }}</span>
            </div>
            <div class="locator-chain-list">
              <div v-for="(item, idx) in locatorChainDraft" :key="idx" class="locator-chain-item">
                <span class="locator-chain-index" :class="{'is-primary': idx === 0}">{{ idx + 1 }}</span>
                <Select v-model:value="item.type" class="locator-chain-type"
                        :placeholder="$t('element.form.locatorTypePlaceholder')"
                        :options="locatorTypeSelectOptions"/>
                <Input v-model:value="item.value" class="locator-chain-value"
                       :placeholder="item.type === 'ROLE' ? $t('element.form.roleValuePlaceholder') : $t('element.form.locatorValuePlaceholder')"/>
                <div class="locator-chain-actions">
                  <Button type="text" size="small" title="上移" :disabled="idx === 0" @click="moveChainItem(idx, -1)">
                    <template #icon>
                      <icon-up/>
                    </template>
                  </Button>
                  <Button type="text" size="small" title="下移" :disabled="idx === locatorChainDraft.length - 1"
                          @click="moveChainItem(idx, 1)">
                    <template #icon>
                      <icon-down/>
                    </template>
                  </Button>
                  <Button type="text" size="small" danger title="删除" :disabled="locatorChainDraft.length <= 1"
                          @click="removeChainItem(idx)">
                    <template #icon>
                      <icon-delete/>
                    </template>
                  </Button>
                </div>
              </div>
            </div>
            <Button block type="dashed" class="locator-chain-add-btn" @click="addChainItem">
              <template #icon>
                <icon-plus/>
              </template>
              {{ $t('element.form.addCandidate') }}
            </Button>
          </div>
        </FormItem>
        <FormItem name="description" label="元素描述" class="element-desc-item">
          <TextArea v-model:value="addOrUpdateElementForm.description" allow-clear :maxlength="50" show-count
                    style="width: 100%" :auto-size="{ minRows: 2, maxRows: 4 }"/>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'ElementList' };
</script>

<script lang="ts" setup>
import {IconFolder, IconRight} from '@/ui/icons';
import {computed, onMounted, ref, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import { App, Button, Card, Col, Divider, Dropdown, Form, FormItem, Input, InputSearch, Modal, Pagination, Row, Select, SpaceCompact, Table, TextArea, Tooltip, Tree } from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import type { FormInstance } from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import {ElementVO} from "@/types/vo/ElementVO";
import {Element, LocatorChainItem} from "@/types/domain/Element";
import {LOCATOR_TYPE_OPTIONS} from "@/types/enum/element/ElementLocatorType";
import {
  add,
  deleteElementBatch,
  deleteElementOrFolder,
  getElementById,
  getFolderList,
  pageElementList,
  update, updateElementSort
} from "@/api/MyApi/element";
import {ElementQueryDTO} from "@/types/dto/queryDTO/ElementQueryDTO";
import {BasePageQueryDTO} from "@/types/dto/queryDTO/BasePageQueryDTO";
import {Pagination as PaginationState} from "@/types/global";
import {useProjectStore} from "@/store";
import {useResizableSidebar} from "@/hooks/useResizableSidebar";

// 当前是否全部展开
const isExpandAll = ref(true);

// 与 API 树一致：保留拖拽能力，但不显示拖拽把手图标
const draggableConfig = { icon: false };

// 目录树展开的节点
const expandedKeys = ref<(string | number)[]>([]);
const collectFolderKeys = (nodes: any[]): (string | number)[] =>
    nodes.flatMap((n) => (n?.id == null ? [] : [n.id, ...(n.children?.length ? collectFolderKeys(n.children) : [])]));

// 弹窗模式
const modalMode = ref('新建');

// 搜索的元素
const searchKey = ref('');

// 当前选择的目录
const selectedFolder = ref<number | null>(0);

// 当前步骤详情
const currentStepDetail = ref(false);

// 添加目录对话框开关
const addFolderVisible = ref(false);


// 添加目录表单
const addOrUpdateFolderForm = ref<Element>(new Element());

// 添加元素对话框开关
const addOrUpdateElementVisible = ref(false);

// 添加元素表单引用
const addElementFormRef = ref<FormInstance>();

// 添加元素表单
const addOrUpdateElementForm = ref<Element>(new Element());

// 目录树列表
const folderTree = ref<ElementVO[]>([]);

const projectStore = useProjectStore();
const { message, modal } = App.useApp();

// ===== 左侧目录树：可拖拽伸缩 + 拖拽隐藏（与场景库共用 composable）=====
const {sidebarWidth, isSidebarCollapsed, sideColStyle, startResizeSidebar} = useResizableSidebar();

const {t} = useI18n();

// 定位类型下拉选项
const locatorTypeOptions = LOCATOR_TYPE_OPTIONS;
const locatorTypeSelectOptions = computed(() =>
    locatorTypeOptions.map((o) => ({ label: t(o.labelKey), value: o.value }))
);

// 定位链编辑草稿（元素表单）
const locatorChainDraft = ref<LocatorChainItem[]>([]);

// 打开元素表单时初始化定位链草稿：优先用已有链，空链由主定位合成
const initLocatorChainDraft = () => {
  const chain = addOrUpdateElementForm.value.locatorChain;
  if (chain && chain.length > 0) {
    locatorChainDraft.value = chain.map((c) => ({
      ...c,
      type: (c.type || '').toUpperCase(),
      value: c.value || '',
    }));
  } else if (addOrUpdateElementForm.value.locatorType || addOrUpdateElementForm.value.locatorValue) {
    locatorChainDraft.value = [{
      type: (addOrUpdateElementForm.value.locatorType || '').toUpperCase(),
      value: addOrUpdateElementForm.value.locatorValue || '',
    }];
  } else {
    locatorChainDraft.value = [{type: '', value: ''}];
  }
};

const addChainItem = () => {
  locatorChainDraft.value.push({type: '', value: ''});
};

const removeChainItem = (idx: number) => {
  locatorChainDraft.value.splice(idx, 1);
};

const moveChainItem = (idx: number, offset: number) => {
  const target = idx + offset;
  if (target < 0 || target >= locatorChainDraft.value.length) return;
  const list = locatorChainDraft.value;
  const tmp = list[idx];
  list[idx] = list[target];
  list[target] = tmp;
};

const sortFolderTree = (nodes: ElementVO[] = []): ElementVO[] =>
    [...nodes]
        .sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)))
        .map((node) => (node.children ? {...node, children: sortFolderTree(node.children)} : node));

const sortElements = (list: Element[] = []): Element[] =>
    [...list].sort((a, b) => (Number(a.sort ?? 0) - Number(b.sort ?? 0)) || (Number(a.id ?? 0) - Number(b.id ?? 0)));

// 加载目录列表
const reloadFolderTree = async () => {
  const folderList = await getFolderList(String(projectStore.getProjectId ?? ''));
  folderTree.value = sortFolderTree(folderList.data || []);
}

const pagination = ref<PaginationState>({current: 0, total: 0, ...new BasePageQueryDTO()});

// 加载元素列表
const reloadElementList = async () => {
  let elList;
  searchElementForm.value.projectId = String(projectStore.getProjectId ?? '');
  elList = await pageElementList(searchElementForm.value);
  elementList.value = sortElements(elList.data?.records || []);
  pagination.value.current = elList.data?.current ?? 0;
  pagination.value.pageSize = elList.data?.size ?? 0;
  pagination.value.total = elList.data?.total ?? 0;
}
onMounted(async () => {
  // 获取目录列表
  await reloadFolderTree();

  // 获取元素列表
  await reloadElementList();

  // 初始化的时候，默认展开目录树
  handleFolderTreeExpand();
})

// 搜索元素表单
const searchElementForm = ref<ElementQueryDTO>(new ElementQueryDTO());

// 元素table列定义
const elementColumns = [
  {
    title: '元素名称',
    dataIndex: 'elementName',
  },
  {
    title: '元素描述',
    dataIndex: 'description',
  },
  {
    title: '定位类型',
    dataIndex: 'locatorType',
  },
  {
    title: '定位值',
    dataIndex: 'locatorValue',
  },
  {
    title: '更新时间',
    dataIndex: 'updatedAt',
  },
  {
    title: '操作',
    width: 150,
    key: 'operation',
  },
]


// 元素列表
const elementList = ref<Element[]>([]);


// 当前勾选的元素行
const selectRowSelection = ref<string[]>([]);
const onSelectRowChange = (keys: (string | number)[]) => {
  selectRowSelection.value = keys as string[];
};
const elementRowSelection = computed(() => ({
  selectedRowKeys: selectRowSelection.value,
  onChange: onSelectRowChange,
}));
const showTotalText = (total: number) => `共 ${total} 条`;
const batchMenuItems = [
  { key: 'batchDelete', label: '批量删除' },
  { key: 'batchMove', label: '批量移动(待做...)', disabled: true },
];
const folderMenuItems = (node: any) => {
  const items: any[] = [
    { key: 'addFolder', label: '新建子目录' },
    { key: 'addElement', label: '新建元素' },
    { key: 'editFolder', label: '编辑目录' },
  ];
  if (node && node.id != null && node.id != 0) {
    items.push({ key: 'deleteFolder', label: '删除目录' });
  }
  return items;
};
const handleFolderMenuClick = (key: string, node: any) => {
  if (key === 'addFolder') return userAddSubFolder(node.id);
  if (key === 'addElement') return userAddSubElement(node.id);
  if (key === 'editFolder') return userAddOrUpdateFolder('编辑', node);
  if (key === 'deleteFolder') return handleFolderDelete(node.id);
};

// 元素列表拖拽
// antdv-next 的 drop 载荷：{ event, node(落点), dragNode, dropPosition, dropToGap }，
// 这里归一成 0=拖入内部 / -1=放前面 / 1=放后面
const onDrop = async (info: any) => {
  const {dragNode, node: dropNode, dropToGap} = info;
  if (!dragNode || !dropNode) return;
  let dropPosition: number;
  if (!dropToGap) {
    dropPosition = 0;
  } else {
    const lastIdx = Number(String(dropNode.pos ?? '0').split('-').pop());
    dropPosition = info.dropPosition <= lastIdx ? -1 : 1;
  }

  const data: any[] = treeData.value;

  // 如果拖拽节点id是0 or null 就直接返回
  if (!dragNode.id || dragNode.id === 0) {
    message.warning('根节点无法拖拽');
    return;
  }

  const loop = async (
      data: any[],
      key: number,
      callback: (item: any, index: number, arr: any[]) => void
  ): boolean => {
    return data.some((item, index, arr) => {
      if (item.id === key) {
        callback(item, index, arr);
        return true;
      }
      if (item.children && item.children.length > 0) {
        return loop(item.children, key, callback);
      }
      return false;
    });
  };

  // 从原位置移除拖拽节点
  loop(data, dragNode.id, (_, index, arr) => {
    arr.splice(index, 1);
  });

  // 根据拖拽位置插入到新位置
  if (dropPosition === 0) {
    // 作为子节点插入
    loop(data, dropNode.id, (item) => {
      item.children = item.children || [];

      // 更新拖拽节点的父节点ID
      dragNode.parentId = item.id;

      // 设置 sort 为子节点数量 + 1（从1开始）
      dragNode.sort = item.children.length + 1;

      item.children.push(dragNode);
    });
  } else {
    // 作为同级节点插入
    loop(data, dropNode.id, (_, index, arr) => {
      const insertIndex = dropPosition < 0 ? index : index + 1;

      // 更新拖拽节点的父节点ID
      dragNode.parentId = dropNode.parentId;

      // 重新计算所有同级节点的 sort（从1开始）
      arr.splice(insertIndex, 0, dragNode);

      // 重新排序所有节点，sort 从1开始递增
      arr.forEach((node, idx) => {
        node.sort = idx + 1;
      });
    });
  }

  const result = await updateElementSort(data[0].children);
  if (result.data === true) {
    message.success("更新成功");
  } else {
    message.error({
      content: "更新失败",
      duration: 1
    })
  }
  await reloadFolderTree();
  return;
}

const addFormRef = ref<FormInstance>();

// 添加目录表单校验规则
const addFormRules = {
  parentId: [
    {
      required: true,
      message: '请选择父目录',
    },
  ],
  elementName: [
    {
      required: true,
      message: '请输入目录名称',
    },
  ]
};

// 当前编辑的目录
const currentEditFolder = ref<string>('');

// 添加/编辑目录
const userAddOrUpdateFolder = (mode: string, folder: Element | null) => {
  currentEditFolder.value = folder?.id;
  modalMode.value = mode
  addFolderVisible.value = true;
  if (folder != null) {
    addOrUpdateFolderForm.value = folder;
  } else {
    addOrUpdateFolderForm.value.elementType = 'FOLDER';
  }
}

// 添加子目录
const userAddSubFolder = (parentId: string) => {
  modalMode.value = '新建';
  addFolderVisible.value = true;
  addOrUpdateFolderForm.value.elementType = 'FOLDER';
  addOrUpdateFolderForm.value.parentId = parentId;
}

// 在目录下添加元素
const userAddSubElement = (parentId: string) => {
  addOrUpdateElementVisible.value = true;
  // 重建表单，避免残留上次编辑的 id 导致误走更新分支
  addOrUpdateElementForm.value = {...new Element(), elementType: 'ELEMENT', parentId};
  initLocatorChainDraft();
}


// 取消添加目录
const handleCancel = () => {
  addFolderVisible.value = false;
  // 清除校验状态
  addFormRef.value.clearValidate();
  addOrUpdateFolderForm.value = {};
}

// 确认添加目录
const handleFolderBeforeOk = async () => {
  try {
    await addFormRef.value?.validate();
  } catch {
    return;
  }

  const folderPayload: ElementVO = {...addOrUpdateFolderForm.value};
  delete folderPayload.children;
  let result;
  // 判断是否有id，如果有就是更新
  if (folderPayload.id != null) {
    result = await update(folderPayload);
  } else {
    folderPayload.projectId = String(projectStore.getProjectId ?? '');
    result = await add(folderPayload);
  }

  if (result.data === true) {
    message.success({
      content: `'${modalMode.value}成功'`,
      duration: 1
    })
    // 清空添加表单
    addOrUpdateFolderForm.value = {};
    await reloadFolderTree();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  addFolderVisible.value = false;
};


// 取消添加元素
const handleElementCancel = () => {
  addOrUpdateElementVisible.value = false;
  // 清除校验状态
  addElementFormRef.value.clearValidate();
  addOrUpdateElementForm.value = {};
  locatorChainDraft.value = [];

}

// 点击添加/编辑元素
const userAddOrUpdateElement = async (mode: string, element: Element | undefined) => {
  modalMode.value = mode;
  if (element?.id != null) {
    const result: any = await getElementById(element.id);
    const detail = result.data || element;
    addOrUpdateElementForm.value = {...new Element(), ...detail};
    addOrUpdateElementForm.value.parentId = detail.parentId ?? (selectedFolder.value ?? 0);
  } else {
    addOrUpdateElementForm.value = {...new Element(), elementType: 'ELEMENT'};
    addOrUpdateElementForm.value.parentId = selectedFolder.value ? selectedFolder.value : 0;
  }
  initLocatorChainDraft();
  addOrUpdateElementVisible.value = true;
}

// 添加元素表单校验（定位链在提交时单独校验）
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
}

// 确认添加元素
const handleElementBeforeOk = async () => {
  try {
    await addElementFormRef.value?.validate();
  } catch {
    return;
  }

  // 过滤空候选，要求至少保留一个完整的定位（类型 + 值）
  const validChain = locatorChainDraft.value
      .map((c) => ({...c, type: (c.type || '').trim().toUpperCase(), value: (c.value || '').trim()}))
      .filter((c) => c.type && c.value);
  if (validChain.length === 0) {
    message.error({
      content: t('element.form.chainRequired'),
      duration: 2
    });
    return false;
  }
  // 链第一项同步为主定位字段（后端也有兜底）
  addOrUpdateElementForm.value.locatorChain = validChain;
  addOrUpdateElementForm.value.locatorType = validChain[0].type;
  addOrUpdateElementForm.value.locatorValue = validChain[0].value;

  let result;
  if (addOrUpdateElementForm.value.id != null) {
    // id不为空代表是更新
    result = await update(addOrUpdateElementForm.value);
  } else { // 添加
    addOrUpdateElementForm.value.projectId = String(projectStore.getProjectId ?? '');
    result = await add(addOrUpdateElementForm.value);
  }
  if (result.data === true) {
    message.success({
      content: `${modalMode.value}成功`,
      duration: 1
    })
    // 保存成功后刷新列表（「全部元素」视图下 selectedFolder 为 null 也要刷新）
    await reloadElementList();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  addOrUpdateElementVisible.value = false;
}

// 点击选择目录
const selectFolder = async (data: any) => {
  selectedFolder.value = data[0];
  searchElementForm.value = new ElementQueryDTO();
  searchElementForm.value.parentId = data[0];
  await reloadElementList();
}

// 获取全部元素
const allElement = async () => {
  // 清空当前选择的目录
  selectedFolder.value = null;
  searchElementForm.value = new ElementQueryDTO();
  searchElementForm.value.parentId = null;
  await reloadElementList();
}

// 搜索目录的结果树
const treeData = computed(() => {
  if (!searchKey.value) return folderTree.value;
  return searchData(searchKey.value);
})

// 搜索的目录
const searchData = (keyword: any) => {
  const loop = (data: any) => {
    const result: any = [];
    data.forEach((item: any) => {
      if (item.elementName.indexOf(keyword) > -1) {
        result.push({...item});
      } else if (item.children) {
        const filterData = loop(item.children);
        if (filterData.length) {
          result.push({
            ...item,
            children: filterData
          })
        }
      }
    })
    return result;
  }
  return loop(folderTree.value);
}

// 过滤之后的选择目录
const selectableTreeNode = computed(() => {
  if (modalMode.value == '新建') return folderTree.value;
  if (!currentEditFolder.value) return folderTree.value;
  return filterNodeAndSubNode(currentEditFolder.value);
});

// 过滤节点及其子节点
const filterNodeAndSubNode = (nodeId: string) => {
  const deepCloneAndFilter = (node: any): any | null => {
    // 如果是目标节点，返回null表示过滤掉
    if (node.id === nodeId) return null;

    // 创建新节点（深拷贝）
    const newNode = {...node};

    // 递归处理子节点
    if (node.children?.length) {
      const filteredChildren = node.children
          .map(deepCloneAndFilter)
          .filter((child: any) => child !== null);

      newNode.children = filteredChildren.length ? filteredChildren : undefined;
    }

    return newNode;
  };

  // 处理根节点是目标的情况
  if (folderTree.value[0]?.id === nodeId) return [];

  // 处理普通情况
  const filteredRoot = deepCloneAndFilter(folderTree.value[0]);
  return filteredRoot ? [filteredRoot] : [];
};


// 删除目录 or 元素
const deleteFolderOrElement = async (id: string) => {
  const result = await deleteElementOrFolder(id);
  if (result.data === true) {
    message.success({
      content: '删除成功',
      duration: 1
    })
    // 重新加载目录和元素
    await reloadFolderTree();
    await reloadElementList();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
}

// 删除目录的确认框
const handleFolderDelete = async (deleteId: string) => {
  modal.warning({
    title: '确认删除？',
    content: '删除后，该目录及子目录、元素将不再可见。',
    cancelText: '取消',
    okText: '确认',
    onOk: async () => {
      await deleteFolderOrElement(deleteId);
    }
  });
};


// 删除元素的确认框
const handleElementDelete = async (deleteId: string) => {
  modal.warning({
    title: '确认删除？',
    content: '确认删除该元素吗？',
    cancelText: '取消',
    okText: '确认',
    onOk: async () => {
      await deleteFolderOrElement(deleteId);
    }
  });
};

// 搜索元素列表
const searchElementList = async () => {
  searchElementForm.value.projectId = String(projectStore.getProjectId ?? '');
  searchElementForm.value.parentId = selectedFolder.value as any;
  await reloadElementList();
}

// 重置搜索列表
const resetElementList = async () => {
  searchElementForm.value.elementName = '';
  searchElementForm.value.locatorType = '';
  searchElementForm.value.projectId = String(projectStore.getProjectId ?? '');
  searchElementForm.value.parentId = selectedFolder.value as any;
  await reloadElementList();
}


// 确认批量删除弹窗
const handleBatchDelete = async () => {
  if (selectRowSelection.value.length <= 0) {
    message.error({
      content: '请选择要删除的元素',
      duration: 1
    });
    return;
  }
  modal.warning({
    title: '确认删除？',
    content: '确认删除选中的元素吗？',
    cancelText: '取消',
    okText: '确认',
    onOk: async () => {
      await deleteBatchElement();
    }
  });
}

// 批量删除元素
const deleteBatchElement = async () => {
  // 判断是否是全选
  // 全选，则根据查询条件删除

  const result = await deleteElementBatch(selectRowSelection.value.map((id) => Number(id)));

  if (result.data === true) {
    message.success({
      content: '删除成功',
      duration: 1
    })
    // 清空勾选
    selectRowSelection.value = [];
    // 重新加载目录和元素
    await reloadFolderTree();
    await reloadElementList();
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }

}

// 分页数量变化
const pageSizeChange = async (pageSize: number) => {
  searchElementForm.value.pageSize = pageSize;
  await reloadElementList();
}

// 页码发生变化
const pageNumberChange = async (pageNum: number) => {
  searchElementForm.value.pageNum = pageNum;
  await reloadElementList();
}


// 目录树的展开
const handleFolderTreeExpand = () => {
  isExpandAll.value = !isExpandAll.value
  expandedKeys.value = !isExpandAll.value ? collectFolderKeys(folderTree.value) : [];
}

watch(() => selectedFolder.value, (newVal) => {
  // 切换目录的时候清除已选元素
  selectRowSelection.value = []
}, {deep: true});


watch(
    () => projectStore.getProjectId,
    async (newProjectId, oldProjectId) => {
      if (newProjectId) {
        // 获取目录列表
        await reloadFolderTree();

        // 获取元素列表
        await reloadElementList();

        // 初始化的时候，默认展开目录树
        handleFolderTreeExpand();
      }
    },
    {immediate: true} // 立即执行一次
);

</script>

<style scoped>
.element-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.element-main-row {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.element-col {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.element-side-col {
  flex-shrink: 0;
  transition: none;
}

.element-card {
  display: flex;
  flex-direction: column;
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.element-card :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.element-folder-card :deep(.ant-card-body) {
  padding: 16px 0;
}

.element-tree-search-wrap {
  padding: 0 16px;
  margin-bottom: 8px;
}

.element-tree-search {
  width: 100%;
}

.element-tree-actions {
  display: flex;
  width: 100%;
  padding: 0 16px;
  margin-bottom: 8px;
}

.element-tree-scroll-wrapper {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.element-tree-scroll-inner {
  height: 100%;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 0 16px;
}

.element-tree-scroll-wrapper :deep(.ant-tree-treenode) {
  border-radius: 4px;
}

.element-tree-scroll-wrapper :deep(.ant-tree-node-content-wrapper) {
  overflow: hidden;
  min-width: 0;
  margin: 1px 0;
}

.element-tree-scroll-wrapper :deep(.ant-tree-title) {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  width: 100%;
}

.element-node-title-wrap {
  position: relative;
  display: flex;
  align-items: center;
  flex: 1;
  max-width: 100%;
  min-width: 0;
  padding-right: 24px;
}
.element-node-leaf-icon {
  position: absolute;
  right: calc(100% + 16px);
  top: 50%;
  transform: translateY(-50%);
  font-size: 16px;
  flex-shrink: 0;
}


.element-node-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 更多操作默认隐藏，悬浮时绝对定位到节点标题右侧 */
.element-tree-scroll-wrapper :deep(.ant-tree-treenode) .node-extra-actions {
  position: absolute;
  right: 4px;
  top: 50%;
  transform: translateY(-50%);
  visibility: hidden;
  z-index: 1;
}

.element-tree-scroll-wrapper :deep(.ant-tree-treenode:hover) .node-extra-actions {
  visibility: visible;
}

.node-extra-btn {
  padding: 0 4px;
}

.node-extra-icon {
  color: rgb(var(--primary-6));
  font-size: 12px;
}

/* 左侧伸缩分隔条 */
.element-main-resizer {
  flex-shrink: 0;
  width: 6px;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: col-resize;
  background: transparent;
  user-select: none;
}

.element-main-resizer.is-collapsed {
  width: 4px;
  cursor: col-resize;
  background: transparent;
  border-right: 1px solid var(--color-border-2);
  position: relative;
}

.sidebar-expand-btn {
  position: absolute;
  left: 4px;
  top: 50%;
  transform: translateY(-50%);
  width: 20px;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--color-bg-2);
  border: 1px solid var(--color-border-2);
  border-left: none;
  border-radius: 0 4px 4px 0;
  cursor: pointer;
  z-index: 10;
}

.sidebar-expand-btn:hover {
  background: var(--color-fill-2);
}

.sidebar-expand-icon {
  color: rgb(var(--primary-6));
  font-size: 14px;
}

.element-main-resizer:hover .resizer-line,
.element-main-resizer:active .resizer-line {
  background: rgb(var(--primary-6));
}

.resizer-line {
  width: 2px;
  height: 24px;
  border-radius: 1px;
  background: var(--color-border-2);
}

.element-right-col {
  display: flex;
  flex-direction: column;
  height: 100%;
  flex: 1;
}

.element-list-card :deep(.ant-card-body) {
  padding: 24px 16px 16px;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;

  :deep(.ant-input-affix-wrapper),
  :deep(.ant-input),
  :deep(.ant-select) {
    flex: 1;
    min-width: 0;
  }
}

.filter-label {
  width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--color-text-2);
  text-align: right;
  white-space: nowrap;
}

.filter-actions,
.filter-right-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.element-pagination {
  margin-top: 12px;
  display: flex;
  justify-content: center;
}

/* 新建/编辑元素弹窗与定位链编辑器 */
.element-edit-form {
  width: 100%;
  min-width: 0;
}

.element-edit-form :deep(.ant-form-item) {
  margin-bottom: 16px;
}

.element-edit-form :deep(.ant-form-item-control),
.element-edit-form :deep(.ant-form-item-control-input),
.element-edit-form :deep(.ant-form-item-control-input-content) {
  min-width: 0;
  max-width: 100%;
}

.element-desc-item {
  margin-bottom: 4px !important;
}

.locator-chain-editor {
  width: 100%;
  box-sizing: border-box;
  min-width: 0;
  padding: 12px;
  border: 1px solid var(--ant-color-border-secondary, #f0f0f0);
  border-radius: 8px;
  background: var(--ant-color-fill-quaternary, #fafafa);
}

.locator-chain-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--ant-color-text-secondary, rgba(0, 0, 0, 0.65));
}

.locator-chain-tip-icon {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--ant-color-primary, #1677ff);
}

.locator-chain-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.locator-chain-item {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  box-sizing: border-box;
  padding: 4px 6px;
  background: var(--ant-color-bg-container, #fff);
  border: 1px solid var(--ant-color-border-secondary, #f0f0f0);
  border-radius: 6px;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.locator-chain-item:hover {
  border-color: var(--ant-color-border, #d9d9d9);
}

.locator-chain-index {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ant-color-text-secondary, rgba(0, 0, 0, 0.65));
  background: var(--ant-color-fill-secondary, rgba(0, 0, 0, 0.06));
}

.locator-chain-index.is-primary {
  color: var(--ant-color-primary, #1677ff);
  background: var(--ant-color-primary-bg, #e6f4ff);
}

.locator-chain-type {
  width: 144px;
  flex-shrink: 0;
}

.locator-chain-value {
  flex: 1;
  min-width: 0;
}

.locator-chain-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 2px;
}

.locator-chain-actions :deep(.ant-btn) {
  width: 26px;
  height: 26px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.locator-chain-add-btn {
  margin-top: 10px;
  background: var(--ant-color-bg-container, #fff);
}</style>
