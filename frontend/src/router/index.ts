import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import { useAuthStore } from '@/stores/auth'
import { DEMO_MODE } from '@/config'

declare module 'vue-router' {
  interface RouteMeta {
    /** Only for signed-in users; others go to the login page */
    requiresAuth?: boolean
    /** Only for signed-out users (login, sign-up); signed-in users go to the dashboard */
    guestOnly?: boolean
    /** Only for users with this role; others go to the dashboard */
    role?: 'CUSTOMER' | 'ADJUSTER'
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { guestOnly: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('../views/RegisterView.vue'),
      meta: { guestOnly: true },
      // The public demo has no sign-up; visitors use the demo accounts
      beforeEnter: () => (DEMO_MODE ? { name: 'login' } : true),
    },
    {
      path: '/dashboard',
      name: 'dashboard',
      component: () => import('../views/DashboardView.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/claims/new',
      name: 'new-claim',
      component: () => import('../views/NewClaimView.vue'),
      meta: { requiresAuth: true, role: 'CUSTOMER' },
    },
    {
      path: '/claims/:id/edit',
      name: 'edit-claim',
      component: () => import('../views/EditClaimView.vue'),
      props: true,
      meta: { requiresAuth: true, role: 'CUSTOMER' },
    },
    {
      path: '/claims/:id',
      name: 'claim',
      component: () => import('../views/ClaimDetailView.vue'),
      props: true,
      meta: { requiresAuth: true },
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  await auth.loadUser()
  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.guestOnly && auth.isLoggedIn) {
    return { name: 'dashboard' }
  }
  if (to.meta.role && auth.user?.role !== to.meta.role) {
    return { name: 'dashboard' }
  }
})

export default router
