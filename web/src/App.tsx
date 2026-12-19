import { Navigate, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { UserProvider } from './components/UserContext'
import { Approvals } from './pages/Approvals'
import { SupplierInbox } from './pages/SupplierInbox'
import { Escalations } from './pages/Escalations'
import { NewRequest } from './pages/NewRequest'
import { Orders } from './pages/Orders'
import { Policy } from './pages/Policy'
import { RequestDetail } from './pages/RequestDetail'
import { Requests } from './pages/Requests'

export default function App() {
  return (
    <UserProvider>
      <Routes>
        <Route element={<Layout />}>
          <Route index element={<Navigate to="/new" replace />} />
          <Route path="/new" element={<NewRequest />} />
          <Route path="/requests" element={<Requests />} />
          <Route path="/requests/:id" element={<RequestDetail />} />
          <Route path="/approvals" element={<Approvals />} />
          <Route path="/supplier" element={<SupplierInbox />} />
          <Route path="/orders" element={<Orders />} />
          <Route path="/escalations" element={<Escalations />} />
          <Route path="/policy" element={<Policy />} />
        </Route>
      </Routes>
    </UserProvider>
  )
}
