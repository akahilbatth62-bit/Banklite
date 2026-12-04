import { Navigate, Route, Routes } from 'react-router-dom';
import { RequireAuth } from './auth/RequireAuth';
import { useAuth } from './auth/AuthContext';
import { Layout } from './components/Layout';
import { AccountDetailsPage } from './pages/AccountDetailsPage';
import { AdminPage } from './pages/AdminPage';
import { BillsPage } from './pages/BillsPage';
import { DashboardPage } from './pages/DashboardPage';
import { LoginPage } from './pages/LoginPage';
import { MoveMoneyPage } from './pages/MoveMoneyPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { RegisterPage } from './pages/RegisterPage';

function PublicOnly({ children }: { children: React.ReactElement }) {
  const { user } = useAuth();
  if (user) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/'} replace />;
  return children;
}

export function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/login" element={<PublicOnly><LoginPage /></PublicOnly>} />
        <Route path="/register" element={<PublicOnly><RegisterPage /></PublicOnly>} />
        <Route path="/" element={<RequireAuth role="CUSTOMER"><DashboardPage /></RequireAuth>} />
        <Route path="/accounts/:id" element={<RequireAuth role="CUSTOMER"><AccountDetailsPage /></RequireAuth>} />
        <Route path="/move-money" element={<RequireAuth role="CUSTOMER"><MoveMoneyPage /></RequireAuth>} />
        <Route path="/bills" element={<RequireAuth role="CUSTOMER"><BillsPage /></RequireAuth>} />
        <Route path="/admin" element={<RequireAuth role="ADMIN"><AdminPage /></RequireAuth>} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
