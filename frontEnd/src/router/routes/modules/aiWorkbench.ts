import {DEFAULT_LAYOUT} from '../base';
import {AppRouteRecordRaw} from '../types';

// AI 工作台：独立一级菜单（单页直达，不占折叠分组），评审/用例生成为其隐藏子页并高亮回工作台菜单
const AiWorkbenchMenu: AppRouteRecordRaw = {
    path: '/ai/workbench',
    name: 'AiWorkbenchTop',
    component: DEFAULT_LAYOUT,
    redirect: {name: 'AiWorkbench'},
    meta: {
        locale: 'menu.qa.aiWorkbench',
        icon: 'icon-robot',
        requiresAuth: false,
        order: -2,
        requiresProject: true,
        hideChildrenInMenu: true,
        permission: [
            'qa:ai:use',
        ],
    },
    children: [
        {
            path: '',
            name: 'AiWorkbench',
            component: () => import('@/views/qa/ai/workbench.vue'),
            meta: {
                locale: 'menu.qa.aiWorkbench',
                requiresAuth: false,
                requiresProject: true,
                activeMenu: 'AiWorkbenchTop',
                permission: 'qa:ai:use',
            },
        },
        {
            path: '/ai/review',
            name: 'AiReview',
            component: () => import('@/views/qa/ai/review.vue'),
            meta: {
                locale: 'menu.qa.aiReview',
                requiresAuth: false,
                requiresProject: true,
                hideInMenu: true,
                activeMenu: 'AiWorkbenchTop',
                permission: 'qa:ai:use',
            },
        },
        {
            path: '/ai/caseGen',
            name: 'AiCaseGen',
            component: () => import('@/views/qa/ai/caseGen.vue'),
            meta: {
                locale: 'menu.qa.aiCaseGen',
                requiresAuth: false,
                requiresProject: true,
                hideInMenu: true,
                activeMenu: 'AiWorkbenchTop',
                permission: 'qa:ai:use',
            },
        },
    ],
};

export default AiWorkbenchMenu;
