export default function Logo({ size = 72, withWordmark = false, wordmarkClass = 'text-white' }) {
  return (
    <div className="flex flex-col items-center">
      <img
        src="/logo-mark.png"
        alt="Foodie logo"
        width={size}
        height={size}
        style={{ width: size, height: size, objectFit: 'contain' }}
      />
      {withWordmark && (
        <span
          className={`mt-3 text-[2.6rem] font-bold leading-none tracking-tight ${wordmarkClass}`}
          style={{ letterSpacing: '-0.03em' }}
        >
          foodie
        </span>
      )}
    </div>
  );
}
