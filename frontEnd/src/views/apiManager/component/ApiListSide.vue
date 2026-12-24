<template>
  <Card class="api-list-card">
    <div class="api-list-search-wrap">
      <InputSearch
        :placeholder="$t('api.list.searchPlaceholder')"
        class="api-list-search"
        v-model:value="searchKey"
      />
    </div>
    <SpaceCompact block class="api-list-actions">
      <Tooltip :title="$t('api.list.newFolder')">
        <Button v-permission="'auto:api:create'" style="flex: 1" @click="userAddOrUpdateFolder(undefined)">
          <template #icon>
            <icon-folder-add />
          </template>
        </Button>
      </Tooltip>
      <Dropdown :menu="newInterfaceMenu" :trigger="['click']">
        <Button v-permission="'auto:api:create'" style="flex: 1">
          <template #icon>
            <icon-file />
          </template>
        </Button>
      </Dropdown>
      <Tooltip :title="$t('api.list.importSwagger')">
        <Button v-permission="'auto:api:create'" style="flex: 1" @click="importModalVisible = true">
          <template #icon>
            <icon-upload />
          </template>
        </Button>
      </Tooltip>
      <Tooltip :title="isExpandAll ? $t('api.list.expandAll') : $t('api.list.collapseAll')">
        <Button style="flex: 1" @click="handleApiTreeExpand">
          <template #icon>
            <icon-menu-fold v-if="isExpandAll" />
            <icon-menu-unfold v-if="!isExpandAll" />
          </template>
        </Button>
      </Tooltip>
    </SpaceCompact>
    <div class="api-list-scrollbar">
      <div class="api-list-scroll-body">
        <Tree
          class="api-list-tree"
          :tree-data="treeData"
          :field-names="{ key: 'id', title: 'apiName', children: 'children' }"
          :selected-keys="selectedKeys"
          :expanded-keys="expandedKeys"
          block-node
          :draggable="draggableConfig"
          @update:expanded-keys="handleExpandedKeysChange"
          @select="selectApi"
          @drop="onDrop"
          @dragstart="isDragging = true"
          @dragend="isDragging = false"
        >
          <template #switcherIcon="node">
            <icon-folder v-if="node.data?.apiNode == 'FOLDER'" style="font-size: 16px" />
          </template>
          <template #titleRender="node">
            <div class="tree-node-title">
              <!-- SQL 接口：缩进槽内只放定宽方法名，数据库名在悬浮时显示 -->
              <Tooltip
                v-if="node.apiNode === 'INTERFACE' && node.apiType === ApiType.SQL"
                :title="node.sqlConfig?.dbConnectionName ? `SQL@${node.sqlConfig.dbConnectionName}` : 'SQL'"
                placement="topLeft"
              >
                <span class="api-method-tag" style="color: #16C1F3">SQL</span>
              </Tooltip>
              <!-- HTTP/TCP/WS 接口：显示请求方法 -->
              <span
                v-else-if="node.apiNode === 'INTERFACE'"
                class="api-method-tag"
                :style="{ color: getMethodColor(node.requestMethod) }"
              >
                {{ node.requestMethod || 'GET' }}
              </span>
              <Tooltip
                :title="node.apiName"
                placement="bottomLeft"
                :open="isDragging ? false : !!tooltipVisibleMap[node.id]"
                @open-change="(visible) => (tooltipVisibleMap[node.id] = visible)"
              >
                <span class="tree-node-name">{{ node.apiName }}</span>
              </Tooltip>
              <span class="node-extra-actions" v-if="node.id !== 0" @click.stop>
                <Dropdown :trigger="['click']" :menu="nodeMenu(node)">
                  <Button type="text" size="small" class="node-extra-btn">
                    <template #icon>
                      <icon-more class="node-extra-icon" />
                    </template>
                  </Button>
                </Dropdown>
              </span>
            </div>
          </template>
        </Tree>
      </div>
    </div>
  </Card>

  <!--添加/编辑 目录对话框-->
  <Modal
    :open="folderFormVisible"
    :title="addOrUpdateFolderForm?.id == null ? $t('api.list.newFolder') : $t('api.list.editFolder')"
    :confirm-loading="folderSaving"
    @ok="handleFolderBeforeOk"
    @cancel="folderFormVisible = false"
  >
    <Form
      ref="addOrUpdateFolderFormRef"
      :model="addOrUpdateFolderForm"
      :rules="addFormRules"
    >
      <FormItem name="parentId" :label="$t('api.list.parentFolder')">
        <TreeSelect
          :tree-data="folderList"
          v-model:value="addOrUpdateFolderForm.parentId"
          :placeholder="$t('api.list.parentFolderPlaceholder')"
          :field-names="{
            label: 'apiName',
            value: 'id',
            children: 'children',
          }"
        >
          <template #switcherIcon>
            <icon-folder />
          </template>
        </TreeSelect>
      </FormItem>
      <FormItem name="apiName" :label="$t('api.list.folderName')">
        <Input v-model:value="addOrUpdateFolderForm.apiName" />
      </FormItem>
    </Form>
  </Modal>
  <!--导入 Swagger / OpenAPI 弹窗-->
  <SwaggerImportModal
    v-model:visible="importModalVisible"
    :folder-list="folderList"
    @success="reloadList"
  />
</template>
<script setup lang="ts">
  import { IconFolder, IconUpload } from '@/ui/icons';
  import { computed, onMounted, reactive, ref, watch } from 'vue';
  import { App, Button, Card, Dropdown, Form, FormItem, Input, InputSearch, Modal, SpaceCompact, Tooltip, Tree } from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
  import { ApiRequest } from '@/types/domain/api/ApiRequest';
  import { ApiNodeType } from '@/types/domain/api/apiEnum/ApiNodeType';
  import { ApiType } from '@/types/domain/api/apiEnum/ApiType';
  import { AddApiInterfaceDTO } from '@/types/domain/api/dto/AddApiInterfaceDTO';
  import {
    copyApi,
    deleteApi,
    getApiTreeList,
    getFolderList,
    saveApi,
    updateApiTreeList,
  } from '@/api/MyApi/apiInterface';
  import { useProjectStore } from '@/store';
  import { ApiFolderTreeVO } from '@/types/domain/api/vo/ApiFolderTreeVO';
  import useTeamStore from '@/store/modules/team';
  import usePermission from '@/hooks/permission';
  import SwaggerImportModal from './SwaggerImportModal.vue';
  import { useI18n } from 'vue-i18n';

  const { message, modal } = App.useApp();

  const emit = defineEmits<{
    (e: 'add', apiType: string): void;
    (e: 'updateInterface', interfaceId: number): void;
    (e: 'deleteInterfaceTab', deleteInterfaceId: number): void;
  }>();
  const projectId = useProjectStore().getProjectId as number;
  const { t } = useI18n();

  const permission = usePermission();

  const hasApiCreatePermission = computed(() => permission.hasPermission('auto:api:create'));
  const hasApiUpdatePermission = computed(() => permission.hasPermission('auto:api:update'));
  const hasApiDeletePermission = computed(() => permission.hasPermission('auto:api:delete'));

  const getMethodColor = (method?: string) => {
    switch ((method || 'GET').toUpperCase()) {
      case 'GET': return '#0e8a16';
      case 'POST': return '#0969da';
      case 'PUT': return '#9a6700';
      case 'DELETE': return '#cf222e';
      case 'PATCH': return '#8957e5';
      default: return '#666';
    }
  };

  const searchKey = ref('');

  const currentEditFolder = ref<ApiRequest>({});
  // 目录树列表
  const folderList = ref<ApiFolderTreeVO[]>([]);
  // 当前选择的api（接口的id）
  const selectedApi = ref<number | null>(null);
  const selectedKeys = computed<number[]>(() =>
    selectedApi.value == null ? [] : [selectedApi.value]
  );

  // 目录表单开关
  const folderFormVisible = ref(false);
  const folderSaving = ref(false);
  //
  const interfaceTree = ref<ApiFolderTreeVO[]>([]);
  // 新增/编辑 目录表单
  const addOrUpdateFolderForm = ref<ApiRequest>({});
  const addOrUpdateFolderFormRef = ref();

  // 当前是否全部展开
  const isExpandAll = ref(false);
  const expandedKeys = ref<(string | number)[]>([]);

  // Swagger 导入弹窗开关
  const importModalVisible = ref(false);
  // 拖拽期间禁用节点 title tooltip，避免遮挡落点
  const isDragging = ref(false);
  // 控制每个节点 tooltip 的显隐，拖拽开始时强制全部隐藏
  const tooltipVisibleMap = reactive<Record<string | number, boolean>>({});
  watch(isDragging, (dragging) => {
    if (dragging) {
      Object.keys(tooltipVisibleMap).forEach((key) => {
        tooltipVisibleMap[key] = false;
      });
    }
  });

  // 新建接口下拉：HTTP / SQL
  const newInterfaceMenu = computed(() => ({
    items: [
      { key: 'HTTP', label: t('api.list.httpApi') },
      { key: 'SQL', label: t('api.list.sqlApi') },
    ],
    onClick: ({ key }: { key: string | number }) => userAddInterFace(String(key)),
  }));

  const draggableConfig = computed<any>(() =>
    hasApiUpdatePermission.value ? { icon: false } : false
  );

  // 节点悬浮「更多」菜单（按权限过滤，与原 v-permission 行为一致）
  const nodeMenu = (node: any) => {
    const items: any[] = [];
    if (node.apiNode === ApiNodeType.FOLDER) {
      if (hasApiCreatePermission.value) {
        items.push({ key: 'addSub', label: t('api.list.newSubFolder') });
      }
      if (hasApiUpdatePermission.value) {
        items.push({ key: 'edit', label: t('api.list.editFolder') });
      }
      if (hasApiDeletePermission.value && node.id != null && node.id != 0) {
        items.push({ key: 'delete', label: t('api.list.deleteFolder') });
      }
    } else if (node.apiNode === ApiNodeType.INTERFACE) {
      if (hasApiDeletePermission.value) {
        items.push({ key: 'delete', label: t('api.list.deleteApi') });
      }
      if (hasApiCreatePermission.value && node.id != null && node.id != 0) {
        items.push({ key: 'copy', label: t('api.list.copyApi') });
      }
    }
    return {
      items,
      onClick: ({ key }: { key: string | number }) => handleNodeMenuClick(String(key), node),
    };
  };

  const handleNodeMenuClick = (key: string, node: any) => {
    switch (key) {
      case 'addSub':
        userAddSubFolder(node.id);
        break;
      case 'edit':
        userAddOrUpdateFolder(node);
        break;
      case 'delete':
        handleInterfaceOrFolderDelete(node.id, node.apiNode);
        break;
      case 'copy':
        handleSceneCopy(node.id);
        break;
    }
  };

  const reloadList = async () => {
    const { data } = await getFolderList(projectId);
    folderList.value = data;
    const res = await getApiTreeList(projectId);
    interfaceTree.value = res.data;
    if (isExpandAll.value) {
      expandedKeys.value = collectExpandableKeys(treeData.value);
    }
  };

  onMounted(async () => {
    await reloadList();
  });

  const treeData = computed(() => {
    if (!searchKey.value) return interfaceTree.value;
    return searchData(searchKey.value);
  });

  // 搜索的目录
  const searchData = (keyword: string) => {
    const loop = (data: any) => {
      const result: any = [];
      data.forEach((item: any) => {
        if (String(item.apiName).indexOf(keyword) > -1) {
          result.push({ ...item });
        } else if (item.children) {
          const filterData = loop(item.children);
          if (filterData.length) {
            result.push({
              ...item,
              children: filterData,
            });
          }
        }
      });
      return result;
    };
    return loop(interfaceTree.value);
  };

  // 收集可展开节点（含子节点的目录）
  const collectExpandableKeys = (nodes: any[]): (string | number)[] => {
    const keys: (string | number)[] = [];
    const walk = (list: any[]) => {
      (list || []).forEach((item) => {
        if (item.children && item.children.length) {
          keys.push(item.id);
          walk(item.children);
        }
      });
    };
    walk(nodes);
    return keys;
  };

  // 添加/编辑 目录
  const userAddOrUpdateFolder = (folder: ApiRequest | undefined) => {
    folderFormVisible.value = true;
    if (folder) {
      currentEditFolder.value = folder;
      // 只复制必要的字段，避免携带 children 等树结构数据
      addOrUpdateFolderForm.value = {
        id: folder.id,
        parentId: folder.parentId,
        apiName: folder.apiName,
        apiNode: folder.apiNode,
        projectId: folder.projectId,
        teamId: folder.teamId,
        sort: folder.sort
      };
      selectedApi.value = folder?.id ?? null;
    } else {
      addOrUpdateFolderForm.value = new AddApiInterfaceDTO(ApiNodeType.FOLDER);
    }
  };

  // 新建接口
  const userAddInterFace = (apiType: string) => {
    emit('add', apiType);
  };

  // 目录树的展开
  const handleApiTreeExpand = () => {
    isExpandAll.value = !isExpandAll.value;
    expandedKeys.value = isExpandAll.value
      ? collectExpandableKeys(treeData.value)
      : [];
  };

  const handleExpandedKeysChange = (keys: (string | number)[]) => {
    expandedKeys.value = keys;
  };

  // 接口树列表拖拽
  const onDrop = async ({
    event,
    dragNode,
    node: dropNode,
    dropPosition,
  }: {
    event?: DragEvent;
    dragNode: any;
    node: any;
    dropPosition: number;
  }) => {
    // antd Tree 的 dropPosition 叠加了目标节点在父级中的索引，归一化回 -1/0/1
    const dropPosArr = String(dropNode.pos ?? '').split('-');
    let relativeDropPosition =
      dropPosition - Number(dropPosArr[dropPosArr.length - 1] || 0);
    // antd 仅在目录已展开时才允许“放入目录”；折叠目录的中间区域按原页面语义视为放入
    const rowEl = (event?.target as HTMLElement | undefined)?.closest?.(
      '.ant-tree-treenode'
    );
    if (dropNode.apiNode === ApiNodeType.FOLDER && rowEl && event) {
      const rect = rowEl.getBoundingClientRect();
      const ratio = (event.clientY - rect.top) / rect.height;
      if (ratio > 0.25 && ratio < 0.75) relativeDropPosition = 0;
    }
    // 使用 interfaceTree 的深拷贝，避免搜索状态下只提交部分数据
    const data: any[] = JSON.parse(JSON.stringify(interfaceTree.value));

    // 检查是否允许拖拽：如果都是 SCENE 类型且要作为子节点，不允许
    if (
      relativeDropPosition === 0 &&
      dragNode.sceneType === 'SCENE' &&
      dropNode.sceneType === 'SCENE'
    ) {
      console.warn('SCENE 类型的节点不能作为其他 SCENE 节点的子节点');
      return;
    }

    // 如果拖拽节点id是0 or null 就直接返回
    if (!dragNode.id || dragNode.id === 0) {
      message.warning(t('api.list.rootNoDrag'));
      return;
    }

    const loop = (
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

    // 深拷贝拖拽节点，避免引用问题
    const dragNodeCopy = JSON.parse(JSON.stringify(dragNode));

    // 从原位置移除拖拽节点
    const removed = loop(data, dragNodeCopy.id, (_, index, arr) => {
      arr.splice(index, 1);
    });

    if (!removed) {
      console.error('未找到要拖拽的节点');
      return;
    }

    let inserted = false;

    // 根据拖拽位置插入到新位置
    if (relativeDropPosition === 0) {
      // 作为子节点插入
      inserted = loop(data, dropNode.id, (item) => {
        // 检查目标节点是否允许有子节点
        if (item.apiNode !== 'FOLDER') {
          console.warn('只有 FOLDER 类型的节点才能有子节点');
          return;
        }

        item.children = item.children || [];

        // 更新拖拽节点的父节点ID
        dragNodeCopy.parentId = item.id;

        // 设置 sort 为子节点数量 + 1（从1开始）
        dragNodeCopy.sort = item.children.length + 1;
        item.children.push(dragNodeCopy);
      });
    } else {
      // 作为同级节点插入
      inserted = loop(data, dropNode.id, (_, index, arr) => {
        const insertIndex = relativeDropPosition < 0 ? index : index + 1;

        // 更新拖拽节点的父节点ID
        dragNodeCopy.parentId = dropNode.parentId;

        // 插入节点
        arr.splice(insertIndex, 0, dragNodeCopy);

        // 重新排序所有节点，sort 从1开始递增
        arr.forEach((node, idx) => {
          node.sort = idx + 1;
        });
      });
    }

    if (!inserted) {
      console.error('插入节点失败');
      return;
    }

    const result = await updateApiTreeList(data[0].children);
    if (result.code === 200) {
      message.success(t('api.common.updateSuccess'));
    } else {
      message.error({
        content: t('api.common.updateFailed'),
        duration: 1,
      });
    }
    await reloadList();
    return;
  };

  // 选择API接口
  const selectApi = async (keys: (string | number)[], info: any) => {
    const selectedNodes = info?.selectedNodes || [];
    if (!selectedNodes.length) {
      // 再次点击已选中节点时保持原选中状态（受控 selectedKeys）
      return;
    }
    const node = selectedNodes[0];
    selectedApi.value = (keys?.[0] as number) ?? node.id ?? null;
    if (node.apiNode == ApiNodeType.FOLDER) {
      currentEditFolder.value = node;
    } else if (node.apiNode === ApiNodeType.INTERFACE) {
      emit('updateInterface', node.id);
    }
  };

  // 过滤之后的选择目录
  const selectableTreeNode = computed(() => {
    return filterNodeAndSubNode(currentEditFolder.value.id);
  });

  // 过滤目录节点及其子节点
  const filterNodeAndSubNode = (nodeId: string) => {
    const deepCloneAndFilter = (node: any): any | null => {
      // 如果是目标节点，返回null表示过滤掉
      if (node.id === nodeId) return null;

      // 创建新节点（深拷贝）
      const newNode = { ...node };

      // 递归处理子节点
      if (node.children?.length) {
        const filteredChildren = node.children
          .map(deepCloneAndFilter)
          .filter((child: any) => child !== null);

        newNode.children = filteredChildren.length
          ? filteredChildren
          : undefined;
      }

      return newNode;
    };

    // 处理根节点是目标的情况
    if (folderList.value[0]?.id === nodeId) return [];
    // 处理普通情况
    const filteredRoot = deepCloneAndFilter(folderList.value[0]);
    return filteredRoot ? [filteredRoot] : [];
  };

  const addFormRules = computed(() => ({
    apiName: [
      {
        required: true,
        message: t('api.list.folderNameRequired'),
      },
    ],
    parentId: [
      {
        required: true,
        message: t('api.list.parentFolderRequired'),
      },
    ],
  }));

  // 确认添加目录
  const handleFolderBeforeOk = async () => {
    try {
      await addOrUpdateFolderFormRef.value?.validate();
    } catch (e) {
      return;
    }

    addOrUpdateFolderForm.value.projectId = useProjectStore()
      .getProjectId as number;
    addOrUpdateFolderForm.value.teamId = useTeamStore().getTeamId as number;
    folderSaving.value = true;
    try {
      const res = await saveApi(addOrUpdateFolderForm.value);
      if (res.code === 200) {
        message.success(t('api.common.addSuccess'));
        folderFormVisible.value = false;
        // 重新获取API列表
        await reloadList();
      }
    } finally {
      folderSaving.value = false;
    }
  };

  // 添加子目录
  const userAddSubFolder = async (parentId: number) => {
    // 重置表单，避免保留上一次编辑的数据
    addOrUpdateFolderForm.value = {
      parentId: parentId,
      apiNode: ApiNodeType.FOLDER,
      apiName: ''
    };
    folderFormVisible.value = true;
    selectedApi.value = parentId;
  };

  // 删除目录的确认框
  const handleInterfaceOrFolderDelete = async (
    deleteId: number,
    type: ApiNodeType
  ) => {
    modal.confirm({
      title: t('api.list.confirmDeleteTitle'),
      content:
        type === ApiNodeType.FOLDER
          ? t('api.list.deleteFolderContent')
          : t('api.list.deleteApiContent'),
      cancelText: t('qa.common.cancel'),
      okText: t('api.common.confirm'),
      onOk: async () => {
        const res = await deleteApi(deleteId);
        // 重新加载列表
        if (res.code === 200) {
          await reloadList();
          if (type === ApiNodeType.INTERFACE) {
            // 判断树桩列表的selectKey是不是当前的这个接口
            if (selectedApi.value === deleteId) {
              // 重置selectKey
              selectedApi.value = null;
            }

            // 删除之后，判断删除的这个接口是不是当前正在编辑的节接口，如果是，则activeKey默认取第一个
            emit('deleteInterfaceTab', deleteId);
          }
        }
      },
    });
  };

  const getCurrentFolder = () =>
    currentEditFolder.value ? currentEditFolder.value : folderList.value[0];

  // 复制接口
  const handleSceneCopy = async (apiId: number) => {
    const res = await copyApi(apiId);
    if (res.code === 200) {
      message.success(t('api.common.copySuccess'));
      // 刷新列表
      await reloadList();
    } else {
      message.error(t('api.common.copyFailed'));
    }
  };

  const setSelectedApi = (key: number | null) => {
    selectedApi.value = key;
  };

  const openImportModal = () => {
    importModalVisible.value = true;
  };

  defineExpose({ getCurrentFolder, reloadList, setSelectedApi, openImportModal });
</script>

<style scoped lang="less">
  .api-list-card {
    height: 100%;
    display: flex;
    flex-direction: column;

    :deep(.ant-card-body) {
      padding: 16px 0; /* 上下保留，左右由内部元素各自控制 */
      flex: 1;
      display: flex;
      flex-direction: column;
      overflow: hidden;
    }
  }

  .api-list-search-wrap {
    padding: 0 16px;
    margin-bottom: 8px;
  }

  .api-list-search {
    width: 100%;
  }

  .api-list-actions {
    display: flex;
    width: 100%;
    padding: 0 16px;
    margin-bottom: 8px;
  }

  .api-list-scrollbar {
    flex: 1;
    min-height: 0;
    overflow: hidden;
  }

  .api-list-scroll-body {
    height: 100%;
    overflow-x: hidden;
    overflow-y: auto;
    padding: 0 16px;
  }

  .api-list-tree {
    margin-top: 4px;
  }

  :deep(.ant-tree-treenode) {
    position: relative;
    border-radius: 4px;
  }

  :deep(.ant-tree-node-content-wrapper) {
    min-width: 0;
    margin: 1px 0;
  }

  :deep(.ant-tree-title) {
    display: block;
    min-width: 0;
  }

  .tree-node-title {
    position: relative;
    display: flex;
    align-items: center;
    gap: 6px;
    flex: 1;
    min-width: 0;
    max-width: 100%;
    padding-right: 24px; /* 给悬浮的更多按钮预留位置 */
  }

  .tree-node-name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    flex: 1;
    min-width: 0;
  }

  .api-method-tag {
    /* 定位到标题左侧的缩进槽内，不参与排版，避免把接口名整体右推 */
    position: absolute;
    right: calc(100% + 6px);
    top: 50%;
    transform: translateY(-50%);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 28px;
    padding: 0 2px;
    height: 16px;
    font-size: 10px;
    font-weight: 600;
    line-height: 1;
    flex-shrink: 0;
  }

  .node-extra-actions {
    position: absolute;
    right: 4px;
    top: 50%;
    transform: translateY(-50%);
    visibility: hidden;
    z-index: 1;
  }

  :deep(.ant-tree-treenode:hover) .node-extra-actions {
    visibility: visible;
  }

  .node-extra-btn {
    padding: 0 4px;
  }

  .node-extra-icon {
    color: rgb(var(--primary-6));
    font-size: 12px;
  }
</style>
