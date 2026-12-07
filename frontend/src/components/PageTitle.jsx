export default function PageTitle({ eyebrow = "EAMS WORKSPACE", title, subtitle, action }) {
  return (
    <div className="eams-page-title">
      <div>
        <div className="eams-eyebrow">{eyebrow}</div>
        <h1>{title}</h1>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {action && <div>{action}</div>}
    </div>
  );
}
