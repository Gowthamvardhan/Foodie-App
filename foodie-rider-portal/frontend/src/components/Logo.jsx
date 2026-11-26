export default function Logo({ size = 40 }) {
  return (
    <img
      src="/logo-mark.png"
      alt="foodie"
      className="foodie-mark"
      width={size}
      height={size}
      style={{ width: size, height: size, objectFit: "contain", display: "block" }}
    />
  );
}
