import { useEffect, useRef, useState } from 'react';

const SCENES = [
  {
    id: 0,
    img: '/hero/noodles.jpg',
    alt: 'Slow-motion steaming wok-tossed noodles',
    tag: 'NOW SHOWING · WOK-TOSSED HAKKA NOODLES',
    titleLead: 'Good food, ',
    titleAccent: 'fiery cravings.',
    accentClass: 'chill-accent-rose',
    quote: '“Good vibes, warm bowls, and noodles that twist every busy day into a smile.”',
  },
  {
    id: 1,
    img: '/hero/biryani.jpg',
    alt: 'Slow-motion aromatic Hyderabadi dum biryani',
    tag: 'NOW SHOWING · ROYAL HYDERABADI DUM BIRYANI',
    titleLead: 'Saffron steam, ',
    titleAccent: 'pure joy.',
    accentClass: 'chill-accent-amber',
    quote: '“Life is short—make every spoonful aromatic, royal, and unforgettable.”',
  },
  {
    id: 2,
    img: '/hero/fries.jpg',
    alt: 'Slow-motion crispy golden french fries with cheddar splash',
    tag: 'NOW SHOWING · CRISPY GOLDEN FRENCH FRIES',
    titleLead: 'Golden crunch, ',
    titleAccent: 'happy mood.',
    accentClass: 'chill-accent-yellow',
    quote: '“Crispy on the outside, pure happiness on the inside—shareable, yet rarely shared.”',
  },
  {
    id: 3,
    img: '/hero/burger.jpg',
    alt: 'Slow-motion smoky double smash burger',
    tag: 'NOW SHOWING · SMOKY DOUBLE SMASH BURGER',
    titleLead: 'Take a chill, ',
    titleAccent: 'take a bite.',
    accentClass: 'chill-accent-rose',
    quote: '“Good food is the fastest shortcut to a calm mind and a great mood.”',
  },
];

const DEFAULT_SPEED_MULT = 1.1;
const DEFAULT_REEL_MS = 4500;

export default function ChillHeroSection() {
  const [activeSlide, setActiveSlide] = useState(0);
  const [prevSlide, setPrevSlide] = useState(null);
  const canvasRef = useRef(null);

  const currentScene = SCENES[activeSlide];

  // Slow-motion forward glide duration (longer than reel interval so outgoing slide never stops or reverses during crossfade)
  useEffect(() => {
    document.documentElement.style.setProperty('--ken-duration', '5.8s');
    document.documentElement.style.setProperty('--reel-duration', '4.5s');
  }, []);

  // Auto-advance hero reel forward in a continuous loop
  useEffect(() => {
    const id = setInterval(() => {
      setActiveSlide((prev) => {
        const next = (prev + 1) % SCENES.length;
        setPrevSlide(prev);
        return next;
      });
    }, DEFAULT_REEL_MS);
    return () => clearInterval(id);
  }, []);

  // Ambient sparkle particle canvas
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    const ctx = canvas.getContext('2d');
    if (!ctx) return undefined;

    let rafId = 0;
    const resize = () => {
      canvas.width = canvas.offsetWidth || window.innerWidth;
      canvas.height = canvas.offsetHeight || 560;
    };
    resize();
    window.addEventListener('resize', resize);

    const particles = Array.from({ length: 34 }, () => ({
      x: Math.random() * canvas.width,
      y: Math.random() * canvas.height,
      r: 1.5 + Math.random() * 2.8,
      vy: -0.3 - Math.random() * 0.55,
      vx: (Math.random() - 0.5) * 0.35,
      alpha: 0.35 + Math.random() * 0.5,
    }));

    const tick = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      for (const p of particles) {
        p.y += p.vy * DEFAULT_SPEED_MULT * 1.4;
        p.x += p.vx * DEFAULT_SPEED_MULT * 1.4;
        if (p.y < -10) {
          p.y = canvas.height + 10;
          p.x = Math.random() * canvas.width;
        }
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        ctx.fillStyle = `rgba(254, 226, 226, ${p.alpha})`;
        ctx.fill();
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('resize', resize);
    };
  }, []);

  return (
    <div className="chill-wrapper">
      <section id="heroSection" className="chill-hero">
        <div className="chill-hero-slides" aria-hidden="true">
          {SCENES.map((s, idx) => {
            const isActive = activeSlide === idx;
            const isLeaving = prevSlide === idx && prevSlide !== activeSlide;
            return (
              <div
                key={s.id}
                className={`chill-hero-slide${isActive ? ' active' : ''}${isLeaving ? ' leaving' : ''}`}
              >
                <img src={s.img} alt={s.alt} />
              </div>
            );
          })}
        </div>

        <canvas ref={canvasRef} className="chill-particle-canvas" aria-hidden="true" />
        <div className="chill-hero-overlay" aria-hidden="true" />

        <div className="chill-hero-center">
          <div className="chill-scene-pill">
            <span className="chill-live-dot" />
            <span>{currentScene.tag}</span>
          </div>

          <h1 className="chill-hero-title">
            {currentScene.titleLead}
            <span className={`font-editorial italic ${currentScene.accentClass}`}>
              {currentScene.titleAccent}
            </span>
          </h1>

          <div className="chill-quote-pill">
            <p className="font-editorial italic">{currentScene.quote}</p>
          </div>

          <div className="chill-free-delivery-pill" role="status">
            <span className="chill-moto-badge" aria-hidden="true">
              <svg className="chill-moto-svg" viewBox="0 0 64 44" fill="none" xmlns="http://www.w3.org/2000/svg">
                {/* Speed lines */}
                <path d="M2 16H11" stroke="#F59E0B" strokeWidth="2.6" strokeLinecap="round" />
                <path d="M5 23H13" stroke="#E23744" strokeWidth="2.4" strokeLinecap="round" />
                <path d="M3 30H9" stroke="#F59E0B" strokeWidth="2.2" strokeLinecap="round" />
                {/* Delivery box */}
                <rect x="14" y="10" width="14" height="12" rx="3" fill="#E23744" stroke="#991B1B" strokeWidth="1.8" />
                <path d="M17 15.5H25" stroke="#FEF08A" strokeWidth="2" strokeLinecap="round" />
                {/* Seat & frame */}
                <path d="M26 22H36L43 13H49" stroke="#1E293B" strokeWidth="3.2" strokeLinecap="round" strokeLinejoin="round" />
                <path d="M20 29L29 22H39L47 30" stroke="#E23744" strokeWidth="3.6" strokeLinecap="round" strokeLinejoin="round" />
                {/* Front fork & handlebar */}
                <path d="M44 13L52 31" stroke="#1E293B" strokeWidth="3" strokeLinecap="round" />
                <path d="M45 10L51 11" stroke="#1E293B" strokeWidth="3" strokeLinecap="round" />
                {/* Headlight glow */}
                <circle cx="52.5" cy="15.5" r="3" fill="#FBBF24" stroke="#B45309" strokeWidth="1.2" />
                {/* Rear & front wheels */}
                <circle cx="20" cy="32" r="7.5" fill="#1E293B" stroke="#0F172A" strokeWidth="2" />
                <circle cx="20" cy="32" r="3.2" fill="#F8FAFC" />
                <circle cx="51" cy="32" r="7.5" fill="#1E293B" stroke="#0F172A" strokeWidth="2" />
                <circle cx="51" cy="32" r="3.2" fill="#F8FAFC" />
              </svg>
            </span>
            <span className="chill-free-delivery-text">
              <strong>Free delivery on every order</strong>
              <span className="chill-free-delivery-sep" aria-hidden="true">•</span>
              <em>No minimum spend</em>
            </span>
          </div>
        </div>
      </section>
    </div>
  );
}
