import { Routes } from '@angular/router';
import { Dashboard } from './pages/dashboard/dashboard';
import { NewInspection } from './pages/new-inspection/new-inspection';
import { Reports } from './pages/reports/reports';
import { Login } from './pages/login/login';
import { FarmMap } from './pages/farm-map/farm-map';
import { authGuard, notTechnicianGuard } from './guards/auth.guard';
import { AuditLog } from './pages/audit-log/audit-log';
import { ForgotPassword } from './pages/forgot-password/forgot-password';
import { ResetPassword } from './pages/reset-password/reset-password';
import { UserManagement } from './pages/user-management/user-management';
import { WorkOrders } from './pages/work-orders/work-orders';
import { Profile } from './pages/profile/profile';
import { PanelHistory } from './pages/panel-history/panel-history';
import { FarmManagement } from './pages/farm-management/farm-management';
import { VideoInspection } from './pages/video-inspection/video-inspection';
import { Priorities } from './pages/priorities/priorities';
import { Technicians } from './pages/technicians/technicians';
import { FlightPlanner } from './pages/flight-planner/flight-planner';
import { ForecastPage } from './pages/forecast/forecast';
import { Review } from './pages/review/review';
import { Maintenance } from './pages/maintenance/maintenance';
import { SystemStatusPage } from './pages/system-status/system-status';
import { Quotes } from './pages/quotes/quotes';
import { PublicQuote } from './pages/public-quote/public-quote';

export const routes: Routes = [
    { path: '', redirectTo: '/dashboard', pathMatch: 'full' },
    { path: 'login', component: Login },
    { path: 'forgot-password', component: ForgotPassword },
    { path: 'reset-password', component: ResetPassword },
    { path: 'dashboard', component: Dashboard, canActivate: [authGuard] },
    { path: 'farm-map', component: FarmMap, canActivate: [authGuard] },
    { path: 'new-inspection', component: NewInspection, canActivate: [authGuard] },
    { path: 'video-inspection', component: VideoInspection, canActivate: [notTechnicianGuard] },
    { path: 'reports', component: Reports, canActivate: [authGuard] },
    { path: 'audit-log', component: AuditLog, canActivate: [authGuard] },
    { path: 'work-orders', component: WorkOrders, canActivate: [authGuard] },
    { path: 'technicians', component: Technicians, canActivate: [notTechnicianGuard] },
    { path: 'flight-planner', component: FlightPlanner, canActivate: [notTechnicianGuard] },
    { path: 'forecast', component: ForecastPage, canActivate: [notTechnicianGuard] },
    { path: 'review', component: Review, canActivate: [notTechnicianGuard] },
    { path: 'maintenance', component: Maintenance, canActivate: [notTechnicianGuard] },
    { path: 'system-status', component: SystemStatusPage, canActivate: [authGuard] },
    { path: 'quotes', component: Quotes, canActivate: [notTechnicianGuard] },
    { path: 'quote/:token', component: PublicQuote },
    { path: 'priorities', component: Priorities, canActivate: [notTechnicianGuard] },
    { path: 'user-management', component: UserManagement, canActivate: [authGuard] },
    { path: 'profile', component: Profile, canActivate: [authGuard] },
    { path: 'panel-history', component: PanelHistory, canActivate: [authGuard] },
    { path: 'farm-management', component: FarmManagement, canActivate: [authGuard] },
];