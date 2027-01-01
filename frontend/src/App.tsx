import { useTranslation } from 'react-i18next';
import { createBrowserRouter, Outlet, RouterProvider, ScrollRestoration } from 'react-router';
import { lazyArea } from './common/area';
import { HOME_PATH } from './common/homePath';
import { LEGAL_NOTICE_PATH } from './common/legalNoticePath';
import { PRIVACY_POLICY_PATH } from './common/privacyPolicyPath';
import { ADMINS_PATH } from './feature/admin/adminPaths';
import { APPOINTMENTS_PATH } from './feature/appointment/appointmentPaths';
import { SIGN_IN_PATH } from './feature/auth/signInPath';
import { HISTORY_PATH } from './feature/contacts/contactSyncPaths';
import { CUSTOMERS_PATH } from './feature/customer/customerPaths';
import {
  CUSTOMER_FORGOTTEN_PASSWORD_PATH,
  CUSTOMER_PASSWORD_PATH,
  CUSTOMER_SIGN_IN_PATH,
} from './feature/customersignin/customerSignInPaths';
import {
  ACCOUNT_DELETED_PATH,
  APPOINTMENT_REQUEST_PATH,
  CUSTOMER_SPACE_PATH,
  PAST_APPOINTMENTS_PATH,
} from './feature/customerspace/customerSpacePaths';
import { APPOINTMENT_REQUESTS_PATH } from './feature/requests/appointmentRequestPaths';
import { CALLBACK_REQUESTS_PATH } from './feature/requests/callbackRequestPaths';
import { ROUTE_PATH } from './feature/route/routePaths';
import { SAMPLE_DATA_PATH } from './feature/sample/samplePaths';
import { AreaErrorScreen } from './ui/AreaErrorScreen';
import { DarkBackground } from './ui/DarkBackground';
import { LoadingScreen } from './ui/LoadingScreen';

// The areas of docs/ARCHITECTURE.md: only these imports lead to their screens, so that a visitor of one does not
// download the others.
const publicSite = lazyArea(() => import('./publicSite'));
const customerSpace = lazyArea(() => import('./customerSpace'));
const adminApp = lazyArea(() => import('./adminApp'));

function AdminAppLoading() {
  const { t } = useTranslation();
  return <LoadingScreen brand="app.title" text={t('server.loading')} />;
}

const router = createBrowserRouter([
  {
    // Around the areas, so that the router still shows its own message for the errors they leave to it.
    children: [
      {
        HydrateFallback: DarkBackground,
        errorElement: <AreaErrorScreen brand="company.name" />,
        children: [
          {
            // Around every page of the public site, so that none shows while it is closed.
            lazy: publicSite(({ RequirePublicSite }) => ({
              element: (
                <RequirePublicSite appPath={CUSTOMERS_PATH}>
                  {/* A page opened from the footer shows its top. */}
                  <ScrollRestoration />
                  <Outlet />
                </RequirePublicSite>
              ),
            })),
            children: [
              {
                path: HOME_PATH,
                lazy: publicSite(({ HomePage }) => ({
                  element: <HomePage appPath={CUSTOMERS_PATH} customerSignInPath={CUSTOMER_SIGN_IN_PATH} />,
                })),
              },
              {
                path: LEGAL_NOTICE_PATH,
                lazy: publicSite(({ LegalNoticePage }) => ({ Component: LegalNoticePage })),
              },
              {
                path: PRIVACY_POLICY_PATH,
                lazy: publicSite(({ PrivacyPolicyPage }) => ({ Component: PrivacyPolicyPage })),
              },
            ],
          },
        ],
      },
      {
        HydrateFallback: DarkBackground,
        errorElement: <AreaErrorScreen brand="company.name" />,
        children: [
          {
            // Around every page of the customer space, so that none shows while the customer accounts are closed.
            lazy: customerSpace(({ RequireCustomerAccount }) => ({
              element: (
                <RequireCustomerAccount homePath={HOME_PATH}>
                  <Outlet />
                </RequireCustomerAccount>
              ),
            })),
            children: [
              { path: CUSTOMER_SPACE_PATH, lazy: customerSpace((space) => ({ Component: space.CustomerSpacePage })) },
              {
                path: APPOINTMENT_REQUEST_PATH,
                lazy: customerSpace((space) => ({ Component: space.AppointmentRequestPage })),
              },
              {
                path: PAST_APPOINTMENTS_PATH,
                lazy: customerSpace((space) => ({ Component: space.PastAppointmentsPage })),
              },
              {
                path: ACCOUNT_DELETED_PATH,
                lazy: customerSpace((space) => ({ Component: space.AccountDeletedPage })),
              },
              {
                path: CUSTOMER_SIGN_IN_PATH,
                lazy: customerSpace((space) => ({ Component: space.CustomerSignInPage })),
              },
              {
                path: CUSTOMER_PASSWORD_PATH,
                lazy: customerSpace(({ PasswordPage }) => ({ element: <PasswordPage key="first" /> })),
              },
              {
                path: CUSTOMER_FORGOTTEN_PASSWORD_PATH,
                lazy: customerSpace(({ PasswordPage }) => ({ element: <PasswordPage key="forgotten" forgotten /> })),
              },
            ],
          },
        ],
      },
      {
        HydrateFallback: AdminAppLoading,
        errorElement: <AreaErrorScreen brand="app.title" />,
        children: [
          {
            path: SIGN_IN_PATH,
            lazy: adminApp(({ SignInPage }) => ({
              element: <SignInPage appPath={CUSTOMERS_PATH} homePath={HOME_PATH} />,
            })),
          },
          {
            lazy: adminApp(({ RequireAdmin, AppShell }) => ({
              element: (
                <RequireAdmin>
                  <AppShell />
                </RequireAdmin>
              ),
            })),
            children: [
              { path: CUSTOMERS_PATH, lazy: adminApp((app) => ({ Component: app.CustomersPage })) },
              { path: `${CUSTOMERS_PATH}/:customerId`, lazy: adminApp((app) => ({ Component: app.CustomersPage })) },
              {
                path: `${CUSTOMERS_PATH}/:customerId${APPOINTMENTS_PATH}`,
                lazy: adminApp((app) => ({ Component: app.CustomerAppointmentsPage })),
              },
              { path: APPOINTMENTS_PATH, lazy: adminApp((app) => ({ Component: app.AppointmentsPage })) },
              { path: ROUTE_PATH, lazy: adminApp((app) => ({ Component: app.RoutePage })) },
              {
                path: APPOINTMENT_REQUESTS_PATH,
                lazy: adminApp((app) => ({ Component: app.AppointmentRequestsPage })),
              },
              {
                path: `${APPOINTMENT_REQUESTS_PATH}/:requestId`,
                lazy: adminApp((app) => ({ Component: app.RequestCalendarPage })),
              },
              { path: CALLBACK_REQUESTS_PATH, lazy: adminApp((app) => ({ Component: app.CallbackRequestsPage })) },
              { path: HISTORY_PATH, lazy: adminApp((app) => ({ Component: app.HistoryPage })) },
              { path: ADMINS_PATH, lazy: adminApp((app) => ({ Component: app.AdminsPage })) },
              { path: SAMPLE_DATA_PATH, lazy: adminApp((app) => ({ Component: app.SampleDataPage })) },
            ],
          },
        ],
      },
    ],
  },
]);

export function App() {
  return <RouterProvider router={router} />;
}
