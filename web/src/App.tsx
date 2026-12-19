import { Navigate, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { ToastProvider } from './components/Toast'
import { UserProvider, useUser } from './components/UserContext'
import { homeFor } from './auth/access'
import { Approvals } from './pages/Approvals'
import { SupplierInbox } from './pages/SupplierInbox'
import { Escalations } from './pages/Escalations'
import { NewRequest } from './pages/NewRequest'
import { Orders } from './pages/Orders'
import { Policy } from './pages/Policy'
import { SignIn, SignUp } from './pages/Auth'
import { RequestDetail } from './pages/RequestDetail'
import { Requests } from './pages/Requests'

function Home() {
  const { user } = useUser()
  return user ? <Navigate to={homeFor(user.role)} replace /> : null
}

export default function App() {
  return (
    <UserProvider>
      <ToastProvider>
      <Routes>
        <Route path="/signin" element={<SignIn />} />
        <Route path="/signup" element={<SignUp />} />
        <Route element={<Layout />}>
          <Route index element={<Home />} />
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
      </ToastProvider>
    </UserProvider>
  )
}
