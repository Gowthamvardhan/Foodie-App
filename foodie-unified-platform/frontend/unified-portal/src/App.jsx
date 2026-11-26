import { useEffect, useState } from 'react';
import { Bike, Eye, EyeOff, Lock, MessageSquare, Smartphone, Store, UtensilsCrossed, X } from 'lucide-react';

const PORTAL_PATHS = {
  customer: '/customer/',
  seller: '/seller/dashboard',
  rider: '/rider/',
};

const ROLE_COPY = {
  customer: {
    pill: 'Customer',
    headline: 'Crave it fast.\nFeast in minutes.',
    subtitle:
      'Order fresh dishes from top local kitchens, unlock instant offers, and track every delivery live to your door.',
    cardTitle: 'Customer login',
    cardSubtitle: 'Sign in to order your favorite meals.',
    identifierLabel: 'Registered email address',
    identifierPlaceholder: 'you@foodie.in',
    signupTitle: 'Create customer account',
    signupSubtitle: 'Join Foodie to discover restaurants near you.',
    ctaNew: 'Create an account',
  },
  seller: {
    pill: 'Seller',
    headline: 'Run your kitchen.\nGrow every order.',
    subtitle:
      'Accept live customer orders, update dishes and stock in real time, and track payouts from one restaurant dashboard.',
    cardTitle: 'Seller login',
    cardSubtitle: 'Sign in to manage your restaurant.',
    identifierLabel: 'Email, phone or Store ID',
    identifierPlaceholder: 'kitchen@foodie.in',
    signupTitle: 'Partner with Foodie',
    signupSubtitle: 'Register your restaurant to start receiving live orders.',
    ctaNew: 'Register your restaurant',
  },
  rider: {
    pill: 'Rider',
    headline: 'Ride when you want.\nEarn on every trip.',
    subtitle:
      'Go online, accept nearby food deliveries and see exactly what each trip pays before you start.',
    cardTitle: 'Rider login',
    cardSubtitle: 'Log in to go online.',
    identifierLabel: 'Registered email address',
    identifierPlaceholder: 'rider@foodie.in',
    signupTitle: 'Become a Foodie rider',
    signupSubtitle: 'Register your delivery profile and start earning on every trip.',
    ctaNew: 'Create an account',
  },
};

const ROLE_MEDIA = {
  customer: {
    src: '/login-customer.jpg',
    alt: 'Fresh Hyderabadi biryani, crispy masala dosa, and gourmet burger from Foodie kitchens',
    badge: 'Fresh local kitchens • Live order tracking',
    Icon: UtensilsCrossed,
  },
  seller: {
    src: '/login-seller.jpg',
    alt: 'Foodie partner chef plating a gourmet dish in a modern restaurant kitchen',
    badge: 'Live order queue • Instant menu & payout control',
    Icon: Store,
  },
  rider: {
    src: '/login-rider.jpg',
    alt: 'Foodie delivery rider with crimson thermal backpack on a scooter at golden hour',
    badge: 'Flexible hours • Transparent per-trip earnings',
    Icon: Bike,
  },
};

async function parseJsonSafe(res) {
  const text = await res.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function StepBar({ step, total }) {
  return (
    <div className="step-bar">
      <span className="step-label">
        Step {step} of {total}
      </span>
      <div className="step-dots" aria-hidden="true">
        {Array.from({ length: total }, (_, idx) => {
          const n = idx + 1;
          const cls = n === step ? 'active' : n < step ? 'done' : '';
          return <span key={n} className={`step-dot ${cls}`} />;
        })}
      </div>
    </div>
  );
}

export default function App() {
  const [role, setRole] = useState(() => {
    const params = new URLSearchParams(window.location.search);
    const r = (params.get('role') || 'customer').toLowerCase();
    return ['customer', 'seller', 'rider'].includes(r) ? r : 'customer';
  });

  const [mode, setMode] = useState('login');
  const [signupStep, setSignupStep] = useState(1);
  const [showPassword, setShowPassword] = useState(false);
  const [keepSignedIn, setKeepSignedIn] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [modal, setModal] = useState(null);

  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');

  const [otpIdentifier, setOtpIdentifier] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [otpStep, setOtpStep] = useState(1);

  const [custForm, setCustForm] = useState({ name: '', email: '', phone: '', password: '' });

  const [sellerForm, setSellerForm] = useState({
    restaurantName: '',
    ownerName: '',
    email: '',
    phone: '',
    cuisine: '',
    address: '',
    password: '',
    bankAccountHolderName: '',
    bankAccountNumber: '',
    bankIfscCode: '',
  });

  const [riderForm, setRiderForm] = useState({
    name: '',
    email: '',
    phone: '',
    password: '',
    vehicle: 'Bike',
    vehicleNumber: '',
    licenseNumber: '',
    city: 'Visakhapatnam',
    servicePinCodes: '530001, 530002',
    bankName: '',
    accountHolderName: '',
    bankAccountNumber: '',
    bankIfsc: '',
  });
  const [riderVehiclePhoto, setRiderVehiclePhoto] = useState(null);
  const [riderLicenseDoc, setRiderLicenseDoc] = useState(null);

  const copy = ROLE_COPY[role];
  const media = ROLE_MEDIA[role];

  useEffect(() => {
    const url = new URL(window.location.href);
    url.searchParams.set('role', role);
    window.history.replaceState({}, '', url.toString());
  }, [role]);

  const switchRole = (nextRole) => {
    setRole(nextRole);
    setMode('login');
    setSignupStep(1);
    setError('');
    setNotice('');
    setPassword('');
    setOtpStep(1);
  };

  const handoffCustomer = (data) => {
    localStorage.setItem('foodie_token', data.token);
    let target = PORTAL_PATHS.customer;
    try {
      const raw = sessionStorage.getItem('foodie_pending_cart');
      if (raw) {
        const parsed = JSON.parse(raw);
        if (parsed && parsed.returnTo && parsed.returnTo.startsWith('/customer')) {
          target = parsed.returnTo;
        }
      }
    } catch { /* ignore */ }
    window.location.href = target;
  };

  const handoffSeller = (data) => {
    localStorage.setItem('foodie_seller_session', JSON.stringify(data));
    window.location.href = PORTAL_PATHS.seller;
  };

  const handoffRider = (data) => {
    const user = data.username || data.name || identifier;
    const uid = data.userId || data.profileId || user;
    localStorage.setItem('foodie_rider_token', data.token || '');
    localStorage.setItem('foodie_rider_user', user);
    localStorage.setItem('foodie_rider_user_id', uid);
    window.location.href = PORTAL_PATHS.rider;
  };

  const handleLogin = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    if (!identifier.trim() || !password) {
      setError('Please enter both your login ID and password.');
      return;
    }
    setBusy(true);
    try {
      if (role === 'customer') {
        const res = await fetch('/api/auth/login', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email: identifier.trim(), password }),
        });
        const data = await parseJsonSafe(res);
        if (!res.ok) throw new Error(data?.message || 'Incorrect email or password.');
        handoffCustomer(data);
        return;
      }

      if (role === 'seller') {
        const res = await fetch('/api/seller-gateway/api/auth/login', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ identifier: identifier.trim(), password }),
        });
        const data = await parseJsonSafe(res);
        if (!res.ok) throw new Error(data?.message || 'Invalid seller credentials.');
        handoffSeller(data);
        return;
      }

      if (role === 'rider') {
        const res = await fetch('/api/rider/auth/login', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email: identifier.trim(), password }),
        });
        const data = await parseJsonSafe(res);
        if (!res.ok) throw new Error(data?.message || 'Invalid rider credentials.');
        handoffRider(data);
      }
    } catch (err) {
      setError(
        err.message === 'Failed to fetch'
          ? `Cannot reach the ${copy.pill} service. Make sure the backend is running.`
          : err.message
      );
    } finally {
      setBusy(false);
    }
  };

  const handleCustomerSignup = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await fetch('/api/auth/signup', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(custForm),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) throw new Error(data?.message || 'Could not create customer account.');
      handoffCustomer(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const nextSellerStep = () => {
    setError('');
    if (signupStep === 1) {
      if (!sellerForm.restaurantName.trim() || !sellerForm.ownerName.trim() || !sellerForm.cuisine.trim() || !sellerForm.email.trim()) {
        setError('Please fill in all 4 restaurant details to continue.');
        return;
      }
      setSignupStep(2);
    } else if (signupStep === 2) {
      if (!sellerForm.phone.trim() || !sellerForm.address.trim() || sellerForm.password.length < 6 || !sellerForm.bankAccountHolderName.trim()) {
        setError('Please complete mobile number, address, password (6+ chars), and account holder name.');
        return;
      }
      setSignupStep(3);
    }
  };

  const handleSellerSignup = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await fetch('/api/seller-gateway/api/auth/register', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(sellerForm),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) throw new Error(data?.message || 'Could not register restaurant.');
      if (data?.status === 'PENDING' || !data?.token) {
        setNotice(data?.message || 'Application submitted! Awaiting Admin approval before you can log in.');
        setIdentifier(sellerForm.email);
        setSignupStep(1);
        setMode('login');
        return;
      }
      handoffSeller(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const nextRiderStep = () => {
    setError('');
    if (signupStep === 1) {
      if (!riderForm.name.trim() || !riderForm.phone.trim() || !riderForm.email.trim() || riderForm.password.length < 8) {
        setError('Please fill in your name, mobile, email, and password (8+ characters).');
        return;
      }
      setSignupStep(2);
    } else if (signupStep === 2) {
      if (!riderForm.vehicle.trim() || !riderForm.vehicleNumber.trim() || !riderForm.licenseNumber.trim() || !riderForm.city.trim()) {
        setError('Please fill in all 4 vehicle and city details.');
        return;
      }
      setSignupStep(3);
    } else if (signupStep === 3) {
      if (!riderForm.servicePinCodes.trim() || !riderForm.bankName.trim() || !riderForm.accountHolderName.trim() || !riderForm.bankAccountNumber.trim()) {
        setError('Please fill in your delivery PIN codes and bank details.');
        return;
      }
      setSignupStep(4);
    }
  };

  const handleRiderSignup = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    if (!riderForm.bankIfsc.trim() || !riderVehiclePhoto || !riderLicenseDoc) {
      setError('Please enter your IFSC code and attach both your vehicle photo and driving license.');
      return;
    }
    setBusy(true);
    try {
      const formData = new FormData();
      formData.append('rider', new Blob([JSON.stringify(riderForm)], { type: 'application/json' }));
      formData.append('vehiclePhoto', riderVehiclePhoto);
      formData.append('licenseDocument', riderLicenseDoc);

      const res = await fetch('/api/rider/auth/register', {
        method: 'POST',
        body: formData,
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) throw new Error(data?.message || data?.error || `Could not complete rider registration (${res.status}).`);
      if (data?.status === 'PENDING' || !data?.token) {
        setNotice(data?.message || 'Application submitted! Awaiting Admin approval before you can log in.');
        setIdentifier(riderForm.email);
        setSignupStep(1);
        setMode('login');
        return;
      }
      handoffRider(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleSellerForgotStep1 = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await fetch('/api/seller-gateway/api/auth/forgot-password/request', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ identifier: otpIdentifier.trim() }),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) throw new Error(data?.message || 'Could not send OTP.');
      setNotice(
        data?.devOtp
          ? `OTP sent! (Dev OTP: ${data.devOtp})`
          : 'OTP sent to your registered seller contact.'
      );
      setOtpStep(2);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleSellerForgotStep2 = async (e) => {
    e.preventDefault();
    setError('');
    setNotice('');
    setBusy(true);
    try {
      const res = await fetch('/api/seller-gateway/api/auth/forgot-password/reset', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          identifier: otpIdentifier.trim(),
          otp: otpCode.trim(),
          password: newPassword,
        }),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) throw new Error(data?.message || 'Could not reset password.');
      setNotice('Password updated! You can now sign in with your new password.');
      setMode('login');
      setIdentifier(otpIdentifier.trim());
      setOtpStep(1);
      setOtpCode('');
      setNewPassword('');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="foodie-page">
      <header className="foodie-header">
        <div className="foodie-header-inner">
          <button type="button" className="brand-lockup" onClick={() => { window.location.href = '/customer/'; }}>
            <img
              src="/logo-mark.png"
              alt="Foodie"
              style={{ width: 38, height: 38, objectFit: 'contain', display: 'block' }}
            />
            <span className="brand-name">foodie</span>
          </button>

          <nav className="header-nav" aria-label="Foodie links">
            <button type="button" className="header-link" onClick={() => { window.location.href = '/customer/'; }}>
              Browse Food
            </button>
            <button type="button" className="header-link" onClick={() => setModal('about')}>
              About
            </button>
            <button type="button" className="header-link" onClick={() => setModal('help')}>
              Help
            </button>
          </nav>
        </div>
      </header>

      <main className="foodie-main">
        {/* Left Half: Enlarged Full-Screen Role Photography Showcase */}
        <section className="hero-half">
          <img key={media.src} src={media.src} alt={media.alt} className="hero-bg-img" />
          <div className="hero-bg-scrim" aria-hidden="true" />

          <div className="hero-top">
            <span className="role-only-badge">
              {(() => {
                const RoleIcon = media.Icon;
                return <RoleIcon size={15} strokeWidth={2.2} />;
              })()}
              {role === 'customer' ? 'Foodie Customer' : role === 'seller' ? 'Foodie Seller Partner' : 'Foodie Delivery Partner'}
            </span>
          </div>

          <div className="hero-bottom">
            <span className="hero-photo-badge">
              <span className="hero-photo-dot" />
              {media.badge}
            </span>
            <h1 className="hero-headline">{copy.headline}</h1>
            <p className="hero-subtitle">{copy.subtitle}</p>
            <div className="trust-row">
              <span className="trust-item">
                <Lock size={15} strokeWidth={2.1} />
                Encrypted sign-in
              </span>
              <span className="trust-item">
                <Smartphone size={15} strokeWidth={2.1} />
                Mobile OTP login
              </span>
              <span className="trust-item">
                <MessageSquare size={15} strokeWidth={2.1} />
                In-app support
              </span>
            </div>
          </div>
        </section>

        {/* Right Half: Enlarged Auth Form Card */}
        <section className="form-half" aria-live="polite">
          <div className="auth-card">
            {mode === 'login' && (
              <>
                <h2 className="card-title">{copy.cardTitle}</h2>
                <p className="card-subtitle">{copy.cardSubtitle}</p>

                {error && <div className="alert alert-error" style={{ marginBottom: 16 }}>{error}</div>}
                {notice && <div className="alert alert-success" style={{ marginBottom: 16 }}>{notice}</div>}

                <form className="auth-form" onSubmit={handleLogin}>
                  <div className="field">
                    <label className="field-label" htmlFor="login-identifier">
                      {copy.identifierLabel}
                    </label>
                    <input
                      id="login-identifier"
                      className="input"
                      type="text"
                      value={identifier}
                      onChange={(e) => setIdentifier(e.target.value)}
                      placeholder={copy.identifierPlaceholder}
                      autoComplete="username"
                      required
                    />
                  </div>

                  <div className="field">
                    <div className="field-label-row">
                      <label className="field-label" htmlFor="login-password">
                        Password
                      </label>
                      <button
                        type="button"
                        className="text-link"
                        onClick={() => {
                          setError('');
                          setNotice('');
                          setOtpIdentifier(identifier);
                          setOtpStep(1);
                          setMode('forgot');
                        }}
                      >
                        Forgot password?
                      </button>
                    </div>
                    <div className="input-wrap">
                      <input
                        id="login-password"
                        className="input has-toggle"
                        type={showPassword ? 'text' : 'password'}
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        placeholder="Enter your password"
                        autoComplete="current-password"
                        required
                      />
                      <button
                        type="button"
                        className="eye-btn"
                        onClick={() => setShowPassword((v) => !v)}
                        aria-label={showPassword ? 'Hide password' : 'Show password'}
                      >
                        {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                      </button>
                    </div>
                  </div>

                  <label className="checkbox-row">
                    <input
                      type="checkbox"
                      checked={keepSignedIn}
                      onChange={(e) => setKeepSignedIn(e.target.checked)}
                    />
                    <span>Keep me signed in on this device</span>
                  </label>

                  <button type="submit" className="btn-primary" disabled={busy}>
                    {busy ? 'Signing in...' : 'Log in'}
                  </button>

                  <button
                    type="button"
                    className="btn-secondary"
                    onClick={() => {
                      setError('');
                      setNotice('');
                      setOtpIdentifier(identifier);
                      setOtpStep(1);
                      setMode(role === 'seller' ? 'forgot' : 'otp');
                    }}
                  >
                    Continue with mobile OTP
                  </button>
                </form>

                <div className="card-divider" />
                <p className="card-footer">
                  New to Foodie?
                  <button
                    type="button"
                    className="text-link"
                    onClick={() => {
                      setError('');
                      setNotice('');
                      setSignupStep(1);
                      setMode('signup');
                    }}
                  >
                    {copy.ctaNew}
                  </button>
                </p>
              </>
            )}

            {mode === 'otp' && (
              <>
                <h2 className="card-title">Mobile OTP sign-in</h2>
                <p className="card-subtitle">
                  Enter your registered mobile number or email for {copy.pill.toLowerCase()} verification.
                </p>
                <div className="alert alert-info" style={{ marginBottom: 18 }}>
                  Password sign-in is active for your Foodie {copy.pill} portal. Use your registered email and password on the login form, or contact Foodie support for OTP activation.
                </div>
                <button
                  type="button"
                  className="btn-primary"
                  onClick={() => {
                    setError('');
                    setNotice('');
                    setMode('login');
                  }}
                >
                  Back to password login
                </button>
              </>
            )}

            {mode === 'forgot' && (
              <>
                <h2 className="card-title">Reset password</h2>
                <p className="card-subtitle">
                  {role === 'seller'
                    ? 'Verify with a one-time code sent to your seller account.'
                    : `Recover access to your Foodie ${copy.pill.toLowerCase()} account.`}
                </p>

                {error && <div className="alert alert-error" style={{ marginBottom: 14 }}>{error}</div>}
                {notice && <div className="alert alert-success" style={{ marginBottom: 14 }}>{notice}</div>}

                {role === 'seller' ? (
                  otpStep === 1 ? (
                    <form className="auth-form" onSubmit={handleSellerForgotStep1}>
                      <div className="field">
                        <label className="field-label">Email, phone or Store ID</label>
                        <input
                          className="input"
                          type="text"
                          value={otpIdentifier}
                          onChange={(e) => setOtpIdentifier(e.target.value)}
                          placeholder="kitchen@foodie.in"
                          required
                        />
                      </div>
                      <button type="submit" className="btn-primary" disabled={busy}>
                        {busy ? 'Sending OTP...' : 'Send OTP'}
                      </button>
                    </form>
                  ) : (
                    <form className="auth-form" onSubmit={handleSellerForgotStep2}>
                      <div className="field">
                        <label className="field-label">6-digit OTP</label>
                        <input
                          className="input"
                          type="text"
                          value={otpCode}
                          onChange={(e) => setOtpCode(e.target.value)}
                          placeholder="Enter OTP"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">New password</label>
                        <input
                          className="input"
                          type="password"
                          value={newPassword}
                          onChange={(e) => setNewPassword(e.target.value)}
                          placeholder="Minimum 6 characters"
                          required
                        />
                      </div>
                      <button type="submit" className="btn-primary" disabled={busy}>
                        {busy ? 'Updating...' : 'Update password'}
                      </button>
                    </form>
                  )
                ) : (
                  <div className="alert alert-info" style={{ marginBottom: 16 }}>
                    For {copy.pill.toLowerCase()} password recovery, please contact Foodie Admin support or update your password from Account Settings once signed in.
                  </div>
                )}

                <div className="card-divider" />
                <p className="card-footer">
                  Remembered your password?
                  <button type="button" className="text-link" onClick={() => setMode('login')}>
                    Back to login
                  </button>
                </p>
              </>
            )}

            {/* CUSTOMER CREATE ACCOUNT (4 fields) */}
            {mode === 'signup' && role === 'customer' && (
              <>
                <h2 className="card-title">{copy.signupTitle}</h2>
                <p className="card-subtitle">{copy.signupSubtitle}</p>
                {error && <div className="alert alert-error" style={{ marginBottom: 14 }}>{error}</div>}
                <form className="auth-form" onSubmit={handleCustomerSignup}>
                  <div className="field">
                    <label className="field-label">Full name</label>
                    <input
                      className="input"
                      value={custForm.name}
                      onChange={(e) => setCustForm({ ...custForm, name: e.target.value })}
                      placeholder="e.g. Aarav Sharma"
                      required
                    />
                  </div>
                  <div className="field">
                    <label className="field-label">Email address</label>
                    <input
                      className="input"
                      type="email"
                      value={custForm.email}
                      onChange={(e) => setCustForm({ ...custForm, email: e.target.value })}
                      placeholder="you@foodie.in"
                      required
                    />
                  </div>
                  <div className="field">
                    <label className="field-label">Mobile number</label>
                    <input
                      className="input"
                      value={custForm.phone}
                      onChange={(e) => setCustForm({ ...custForm, phone: e.target.value })}
                      placeholder="+91 98765 43210"
                      required
                    />
                  </div>
                  <div className="field">
                    <label className="field-label">Password</label>
                    <input
                      className="input"
                      type="password"
                      minLength={6}
                      value={custForm.password}
                      onChange={(e) => setCustForm({ ...custForm, password: e.target.value })}
                      placeholder="At least 6 characters"
                      required
                    />
                  </div>
                  <button type="submit" className="btn-primary" disabled={busy}>
                    {busy ? 'Creating account...' : 'Create customer account'}
                  </button>
                </form>
                <div className="card-divider" />
                <p className="card-footer">
                  Already have an account?
                  <button type="button" className="text-link" onClick={() => setMode('login')}>
                    Log in
                  </button>
                </p>
              </>
            )}

            {/* SELLER CREATE ACCOUNT (4 fields per step + Next button) */}
            {mode === 'signup' && role === 'seller' && (
              <>
                <h2 className="card-title">{copy.signupTitle}</h2>
                <p className="card-subtitle">{copy.signupSubtitle}</p>
                <StepBar step={signupStep} total={3} />
                {error && <div className="alert alert-error" style={{ marginBottom: 14 }}>{error}</div>}
                <form className="auth-form" onSubmit={handleSellerSignup}>
                  {signupStep === 1 && (
                    <>
                      <div className="field">
                        <label className="field-label">Restaurant name</label>
                        <input
                          className="input"
                          value={sellerForm.restaurantName}
                          onChange={(e) => setSellerForm({ ...sellerForm, restaurantName: e.target.value })}
                          placeholder="Spice Garden Kitchen"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Owner name</label>
                        <input
                          className="input"
                          value={sellerForm.ownerName}
                          onChange={(e) => setSellerForm({ ...sellerForm, ownerName: e.target.value })}
                          placeholder="Owner full name"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Cuisine</label>
                        <input
                          className="input"
                          value={sellerForm.cuisine}
                          onChange={(e) => setSellerForm({ ...sellerForm, cuisine: e.target.value })}
                          placeholder="North Indian, Biryani"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Email address</label>
                        <input
                          className="input"
                          type="email"
                          value={sellerForm.email}
                          onChange={(e) => setSellerForm({ ...sellerForm, email: e.target.value })}
                          placeholder="kitchen@foodie.in"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-primary" onClick={nextSellerStep}>
                          Next
                        </button>
                      </div>
                    </>
                  )}

                  {signupStep === 2 && (
                    <>
                      <div className="field">
                        <label className="field-label">Mobile number (10 digits)</label>
                        <input
                          className="input"
                          value={sellerForm.phone}
                          onChange={(e) => setSellerForm({ ...sellerForm, phone: e.target.value })}
                          placeholder="9876543210"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Restaurant address</label>
                        <input
                          className="input"
                          value={sellerForm.address}
                          onChange={(e) => setSellerForm({ ...sellerForm, address: e.target.value })}
                          placeholder="Street, area, city"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Password (6+ chars)</label>
                        <input
                          className="input"
                          type="password"
                          minLength={6}
                          value={sellerForm.password}
                          onChange={(e) => setSellerForm({ ...sellerForm, password: e.target.value })}
                          placeholder="At least 6 characters"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Bank account holder name</label>
                        <input
                          className="input"
                          value={sellerForm.bankAccountHolderName}
                          onChange={(e) => setSellerForm({ ...sellerForm, bankAccountHolderName: e.target.value })}
                          placeholder="Account holder name"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-secondary" onClick={() => { setError(''); setSignupStep(1); }}>
                          Back
                        </button>
                        <button type="button" className="btn-primary" onClick={nextSellerStep}>
                          Next
                        </button>
                      </div>
                    </>
                  )}

                  {signupStep === 3 && (
                    <>
                      <div className="field">
                        <label className="field-label">Bank account number</label>
                        <input
                          className="input"
                          value={sellerForm.bankAccountNumber}
                          onChange={(e) => setSellerForm({ ...sellerForm, bankAccountNumber: e.target.value })}
                          placeholder="Account number"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">IFSC code</label>
                        <input
                          className="input"
                          value={sellerForm.bankIfscCode}
                          onChange={(e) => setSellerForm({ ...sellerForm, bankIfscCode: e.target.value })}
                          placeholder="HDFC0001234"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-secondary" onClick={() => { setError(''); setSignupStep(2); }}>
                          Back
                        </button>
                        <button type="submit" className="btn-primary" disabled={busy}>
                          {busy ? 'Registering...' : 'Register restaurant'}
                        </button>
                      </div>
                    </>
                  )}
                </form>
                <div className="card-divider" />
                <p className="card-footer">
                  Already a Foodie partner?
                  <button type="button" className="text-link" onClick={() => { setSignupStep(1); setMode('login'); }}>
                    Log in
                  </button>
                </p>
              </>
            )}

            {/* RIDER CREATE ACCOUNT (4 fields per step + Next button) */}
            {mode === 'signup' && role === 'rider' && (
              <>
                <h2 className="card-title">{copy.signupTitle}</h2>
                <p className="card-subtitle">{copy.signupSubtitle}</p>
                <StepBar step={signupStep} total={4} />
                {error && <div className="alert alert-error" style={{ marginBottom: 14 }}>{error}</div>}
                <form className="auth-form" onSubmit={handleRiderSignup}>
                  {signupStep === 1 && (
                    <>
                      <div className="field">
                        <label className="field-label">Full name</label>
                        <input
                          className="input"
                          value={riderForm.name}
                          onChange={(e) => setRiderForm({ ...riderForm, name: e.target.value })}
                          placeholder="Rider full name"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Mobile number</label>
                        <input
                          className="input"
                          value={riderForm.phone}
                          onChange={(e) => setRiderForm({ ...riderForm, phone: e.target.value })}
                          placeholder="+91 98765 43210"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Email address</label>
                        <input
                          className="input"
                          type="email"
                          value={riderForm.email}
                          onChange={(e) => setRiderForm({ ...riderForm, email: e.target.value })}
                          placeholder="rider@foodie.in"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Password (8+ chars)</label>
                        <input
                          className="input"
                          type="password"
                          minLength={8}
                          value={riderForm.password}
                          onChange={(e) => setRiderForm({ ...riderForm, password: e.target.value })}
                          placeholder="Minimum 8 characters"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-primary" onClick={nextRiderStep}>
                          Next
                        </button>
                      </div>
                    </>
                  )}

                  {signupStep === 2 && (
                    <>
                      <div className="field">
                        <label className="field-label">Vehicle type</label>
                        <select
                          className="input"
                          value={riderForm.vehicle}
                          onChange={(e) => setRiderForm({ ...riderForm, vehicle: e.target.value })}
                        >
                          <option value="Bike">Bike</option>
                          <option value="Scooty">Scooty</option>
                        </select>
                      </div>
                      <div className="field">
                        <label className="field-label">Vehicle number</label>
                        <input
                          className="input"
                          value={riderForm.vehicleNumber}
                          onChange={(e) => setRiderForm({ ...riderForm, vehicleNumber: e.target.value })}
                          placeholder="AP31AB1234"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">License number</label>
                        <input
                          className="input"
                          value={riderForm.licenseNumber}
                          onChange={(e) => setRiderForm({ ...riderForm, licenseNumber: e.target.value })}
                          placeholder="AP3120240012345"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">City</label>
                        <input
                          className="input"
                          value={riderForm.city}
                          onChange={(e) => setRiderForm({ ...riderForm, city: e.target.value })}
                          placeholder="Visakhapatnam"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-secondary" onClick={() => { setError(''); setSignupStep(1); }}>
                          Back
                        </button>
                        <button type="button" className="btn-primary" onClick={nextRiderStep}>
                          Next
                        </button>
                      </div>
                    </>
                  )}

                  {signupStep === 3 && (
                    <>
                      <div className="field">
                        <label className="field-label">Two delivery PIN codes (comma separated)</label>
                        <input
                          className="input"
                          value={riderForm.servicePinCodes}
                          onChange={(e) => setRiderForm({ ...riderForm, servicePinCodes: e.target.value })}
                          placeholder="530001, 530002"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Bank name</label>
                        <input
                          className="input"
                          value={riderForm.bankName}
                          onChange={(e) => setRiderForm({ ...riderForm, bankName: e.target.value })}
                          placeholder="HDFC Bank"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Account holder name</label>
                        <input
                          className="input"
                          value={riderForm.accountHolderName}
                          onChange={(e) => setRiderForm({ ...riderForm, accountHolderName: e.target.value })}
                          placeholder="Full name"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Bank account number</label>
                        <input
                          className="input"
                          value={riderForm.bankAccountNumber}
                          onChange={(e) => setRiderForm({ ...riderForm, bankAccountNumber: e.target.value })}
                          placeholder="123456789012"
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-secondary" onClick={() => { setError(''); setSignupStep(2); }}>
                          Back
                        </button>
                        <button type="button" className="btn-primary" onClick={nextRiderStep}>
                          Next
                        </button>
                      </div>
                    </>
                  )}

                  {signupStep === 4 && (
                    <>
                      <div className="field">
                        <label className="field-label">IFSC code</label>
                        <input
                          className="input"
                          value={riderForm.bankIfsc}
                          onChange={(e) => setRiderForm({ ...riderForm, bankIfsc: e.target.value })}
                          placeholder="HDFC0001234"
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Vehicle photo (JPG/PNG)</label>
                        <input
                          className="input-file"
                          type="file"
                          accept="image/jpeg,image/png,image/webp"
                          onChange={(e) => setRiderVehiclePhoto(e.target.files?.[0] || null)}
                          required
                        />
                      </div>
                      <div className="field">
                        <label className="field-label">Driving license document (PDF/Image)</label>
                        <input
                          className="input-file"
                          type="file"
                          accept="application/pdf,image/jpeg,image/png,image/webp"
                          onChange={(e) => setRiderLicenseDoc(e.target.files?.[0] || null)}
                          required
                        />
                      </div>
                      <div className="step-actions">
                        <button type="button" className="btn-secondary" onClick={() => { setError(''); setSignupStep(3); }}>
                          Back
                        </button>
                        <button type="submit" className="btn-primary" disabled={busy}>
                          {busy ? 'Submitting...' : 'Register as Rider'}
                        </button>
                      </div>
                    </>
                  )}
                </form>
                <div className="card-divider" />
                <p className="card-footer">
                  Already registered?
                  <button type="button" className="text-link" onClick={() => { setSignupStep(1); setMode('login'); }}>
                    Log in
                  </button>
                </p>
              </>
            )}
          </div>
        </section>
      </main>

      {modal && (
        <div className="modal-backdrop" onClick={() => setModal(null)}>
          <div className="modal-box" onClick={(e) => e.stopPropagation()}>
            <div className="modal-head">
              <h3>{modal === 'about' ? 'About Foodie' : 'Foodie Support & Portals'}</h3>
              <button type="button" className="modal-close" onClick={() => setModal(null)}>
                <X size={16} />
              </button>
            </div>
            <div className="modal-body">
              {modal === 'about' ? (
                <>
                  <p>
                    Foodie connects hungry customers, local restaurant kitchens, and delivery
                    partners on one real-time platform.
                  </p>
                  <p>
                    Sign in as a Customer to order meals, as a Seller to manage your live kitchen
                    queue and menu, or as a Rider to accept nearby deliveries and track earnings.
                  </p>
                </>
              ) : (
                <>
                  <p>
                    Choose your role tab (Customer, Seller, or Rider) and sign in with your
                    registered credentials.
                  </p>
                  <div className="demo-box">
                    <strong>Connected Foodie Portals</strong>
                    Unified Login, Customer, Seller &amp; Rider: http://localhost:5173<br />
                    Admin Portal (Separate Port): http://localhost:5174
                  </div>
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
