import { createBrowserRouter, Navigate } from 'react-router'
import { AppLayout } from '@/app/AppLayout'
import { RequireAuth } from '@/app/guards'
import AccountSettingsPage from '@/features/accounts/AccountSettingsPage'
import AccountsPage from '@/features/accounts/AccountsPage'
import { AccountLayout } from '@/features/accounts/AccountLayout'
import HoldingsPage from '@/features/accounts/HoldingsPage'
import DataStatusPage from '@/features/admin/DataStatusPage'
import { useClerkAuth } from '@/auth/mode'
import { ClerkSignIn, ClerkSignUp } from '@/features/auth/ClerkPages'
import LoginPage from '@/features/auth/LoginPage'
import RegisterPage from '@/features/auth/RegisterPage'
import MacroPage from '@/features/macro/MacroPage'
import OverviewPage from '@/features/overview/OverviewPage'
import RiskPage from '@/features/risk/RiskPage'
import FundHoldingsPage from '@/features/securities/FundHoldingsPage'
import FundamentalsPage from '@/features/securities/FundamentalsPage'
import IntelPage from '@/features/securities/IntelPage'
import SecuritiesPage from '@/features/securities/SecuritiesPage'
import { SecurityLayout } from '@/features/securities/SecurityLayout'
import SecurityOverviewPage from '@/features/securities/SecurityOverviewPage'
import SettingsPage from '@/features/settings/SettingsPage'
import StressPage from '@/features/stress/StressPage'
import ValuationPage, { ValuationRedirect } from '@/features/valuation/ValuationPage'
import XRayPage from '@/features/xray/XRayPage'

export const router = createBrowserRouter([
  { path: '/login/*', element: useClerkAuth ? <ClerkSignIn /> : <LoginPage /> },
  { path: '/register/*', element: useClerkAuth ? <ClerkSignUp /> : <RegisterPage /> },
  {
    element: <RequireAuth />,
    children: [{
      element: <AppLayout />,
      children: [
        { index: true, element: <OverviewPage /> },
        { path: 'accounts', element: <AccountsPage /> },
        { path: 'accounts/:id', element: <AccountLayout />, children: [
          { index: true, element: <HoldingsPage /> },
          { path: 'risk', element: <RiskPage /> },
          { path: 'stress', element: <StressPage /> },
          { path: 'settings', element: <AccountSettingsPage /> },
          { path: 'signals', element: <Navigate to=".." relative="path" replace /> },
        ] },
        { path: 'securities', element: <SecuritiesPage /> },
        { path: 'securities/:symbol', element: <SecurityLayout />, children: [
          { index: true, element: <SecurityOverviewPage /> },
          { path: 'fundamentals', element: <FundamentalsPage /> },
          { path: 'valuation', element: <ValuationPage /> },
          { path: 'intel', element: <IntelPage /> },
          { path: 'holdings', element: <FundHoldingsPage /> },
        ] },
        { path: 'xray', element: <XRayPage /> },
        { path: 'valuation', element: <ValuationRedirect /> },
        { path: 'macro', element: <MacroPage /> },
        { path: 'settings', element: <SettingsPage /> },
        { path: 'data', element: <DataStatusPage /> },
        { path: '*', element: <OverviewPage /> },
      ],
    }],
  },
])
