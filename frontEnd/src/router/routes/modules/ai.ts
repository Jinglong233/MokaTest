import {DEFAULT_LAYOUT} from '../base';
import {AppRouteRecordRaw} from '../types';

// AI 中心：保留知识库与 AI 配置两个子菜单；AI 工作台已拆为独立一级菜单（见 aiWorkbench.ts）
const AI: AppRouteRecordRaw = {
    path: '/ai',
    name: 'Ai',
    redirect: '/ai/workbench',
    component: DEFAULT_LAYOUT,
    meta: {
        locale: 'menu.ai',
        icon: 'icon-apps',
        requiresAuth: false,
        order: -1,
        requiresProject: true,
        permission: [
            'knowledge:view',
            'project:aiconfig:update',
        ],
    },
    children: [
        {
            path: 'knowledge',
            name: 'KnowledgeIndex',
            component: () => import('@/views/knowledge/index.vue'),
            meta: {
                locale: 'menu.knowledge',
                requiresAuth: false,
                requiresProject: true,
                ignoreCache: true,
                permission: 'knowledge:view',
            },
        },
        {
            path: 'knowledge/edit',
            name: 'KnowledgeEdit',
            component: () => import('@/views/knowledge/edit.vue'),
            meta: {
                locale: 'menu.knowledge',
                requiresAuth: false,
                requiresProject: true,
                hideInMenu: true,
                activeMenu: 'KnowledgeIndex',
                ignoreCache: true,
                permission: 'knowledge:view',
            },
        },
        {
            path: 'config',
            name: 'AiConfigIndex',
            component: () => import('@/views/aiConfig/index.vue'),
            meta: {
                locale: 'menu.aiConfig',
                requiresAuth: false,
                requiresProject: true,
                ignoreCache: true,
                permission: 'project:aiconfig:update',
            },
        },
    ],
};

export default AI;
