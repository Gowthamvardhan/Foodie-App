import { Navigate, Route, Routes } from "react-router-dom";
import RiderAccessPage from "./pages/RiderAccessPage.jsx";
import RiderLogoutPage from "./pages/RiderLogoutPage.jsx";
import { useAuth } from "./auth.js";

function RiderGate() {
  const { loggedIn } = useAuth();
  if (!loggedIn) {
    window.location.replace("/login?role=rider");
    return null;
  }
  return <RiderAccessPage />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RiderGate />} />
      <Route path="/login" element={<RiderGate />} />
      <Route path="/rider" element={<RiderGate />} />
      <Route path="/logout" element={<RiderLogoutPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
