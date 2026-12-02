import { useRef, useState } from 'react';

const INITIAL_PROFILE = {
  employeeName: 'Aarav Sharma',
  employeeId: 'EMP1024',
  email: 'aarav.sharma@company.com',
  phoneNumber: '9876543210',
  department: 'Engineering',
  designation: 'Software Engineer',
  workLocation: 'Bengaluru HQ',
  shiftTiming: '09:00 AM – 06:00 PM',
  joinedDate: 'March 2024',
  bio: 'Full-stack developer focused on building reliable internal workforce and attendance tools.',
  avatarUrl: '',
};

const VALIDATORS = {
  employeeName(raw) {
    const val = raw.trim();
    if (!val) return 'Employee name is required.';
    if (val.length < 2) return 'Employee name must be at least 2 characters.';
    if (val.length > 100) return 'Employee name must not exceed 100 characters.';
    if (!/^[A-Za-z][A-Za-z\s.'-]*$/.test(val)) {
      return 'Use letters, spaces, dots, apostrophes, or hyphens only.';
    }
    return '';
  },
  employeeId(raw) {
    const val = raw.trim();
    if (!val) return 'Employee ID is required.';
    if (val.length < 2) return 'Employee ID must be at least 2 characters.';
    if (val.length > 50) return 'Employee ID must not exceed 50 characters.';
    if (!/^[A-Za-z0-9]+$/.test(val)) return 'Employee ID must be alphanumeric.';
    return '';
  },
  email(raw) {
    const val = raw.trim();
    if (!val) return 'Email address is required.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(val)) return 'Enter a valid email address.';
    return '';
  },
  phoneNumber(raw) {
    const val = raw.trim();
    if (!val) return ' mobile number is required.';
    if (!/^\d+$/.test(val)) return 'Phone number must contain digits only.';
    if (!/^[6-9]/.test(val)) return 'Indian mobile number must start with 6, 7, 8, or 9.';
    if (val.length !== 10) return 'mobile number must be exactly 10 digits.';
    return '';
  },
  department(raw) {
    const val = raw.trim();
    if (!val) return 'Department is required.';
    if (val.length < 2) return 'Department must be at least 2 characters.';
    if (!/^[A-Za-z][A-Za-z\s&/-]*$/.test(val)) {
      return 'Use letters, spaces, &, /, or hyphens only.';
    }
    return '';
  },
  designation(raw) {
    const val = raw.trim();
    if (!val) return 'Designation is required.';
    return '';
  },
};

const EDIT_FIELDS = [
  { name: 'employeeName', label: 'Full Name', type: 'text', required: true, maxLength: 100 },
  { name: 'employeeId', label: 'Employee ID', type: 'text', required: true, maxLength: 50 },
  { name: 'email', label: 'Work Email', type: 'email', required: true, maxLength: 150 },
  {
    name: 'phoneNumber',
    label: 'Phone Number',
    type: 'tel',
    prefix: '+91',
    required: true,
    inputMode: 'numeric',
    maxLength: 10,
  },
  { name: 'department', label: 'Department', type: 'text', required: true, maxLength: 100 },
  { name: 'designation', label: 'Designation', type: 'text', required: true, maxLength: 100 },
  { name: 'workLocation', label: 'Work Location', type: 'text', required: false, maxLength: 100 },
  { name: 'shiftTiming', label: 'Shift Timing', type: 'text', required: false, maxLength: 60 },
];

const ATTENDANCE_DONUTS = [
  {
    title: 'Working vs Non-Working Days',
    defaultValue: '90.9%',
    defaultCaption: '20/22 work days',
    segments: [
      { key: 'worked', label: 'Worked Days', value: 20, displayValue: '20 days', color: '#78bcb4' },
      { key: 'leave', label: 'Leaves Taken', value: 2, displayValue: '2 days', color: '#f2b866' },
      { key: 'off', label: 'Non-Working', value: 8, displayValue: '8 days', color: '#647b82' },
    ],
  },
  {
    title: 'Avg. Working Hours (9h Shift)',
    defaultValue: '7h 30m',
    defaultCaption: '83.3% active',
    segments: [
      { key: 'active', label: 'Worked Hours', value: 7.5, displayValue: '7h 30m', color: '#78bcb4' },
      { key: 'break', label: 'Non-Work / Break', value: 1.0, displayValue: '1h 00m', color: '#647b82' },
      { key: 'shortfall', label: 'Remaining', value: 0.5, displayValue: '0h 30m', color: '#f2b866' },
    ],
  },
];

const ATTENDANCE_HIGHLIGHTS = [
  { label: 'Working Days', value: '22 Days', tone: 'teal' },
  { label: 'Leaves Taken', value: '2 Days', tone: 'amber' },
  { label: 'Non-Working', value: '8 Days', tone: 'slate' },
];

const MAX_AVATAR_BYTES = 2 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

function DoughnutMetric({ title, defaultValue, defaultCaption, segments }) {
  const [activeKey, setActiveKey] = useState(null);

  const size = 108;
  const strokeWidth = 12;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const total = segments.reduce((sum, item) => sum + item.value, 0) || 1;
  const gapLength = segments.length > 1 ? 3.5 : 0;

  let cumulative = 0;
  const arcs = segments.map((seg) => {
    const rawLength = (seg.value / total) * circumference;
    const arcLength = Math.max(2, rawLength - gapLength);
    const dashOffset = -cumulative;
    cumulative += rawLength;
    const pct = ((seg.value / total) * 100).toFixed(1);
    return { ...seg, arcLength, dashOffset, pct };
  });

  const activeSegment = arcs.find((seg) => seg.key === activeKey);
  const centerValue = activeSegment ? activeSegment.displayValue : defaultValue;
  const centerCaption = activeSegment ? `${activeSegment.pct}%` : defaultCaption;

  return (
    <div className="emp-prof-donut-card">
      <div className="emp-prof-donut-title">{title}</div>
      <div className="emp-prof-donut-row">
        <div className="emp-prof-donut-wrap">
          <svg
            width={size}
            height={size}
            viewBox={`0 0 ${size} ${size}`}
            className="emp-prof-donut-svg"
            role="img"
            aria-label={`${title}: ${defaultValue}`}
          >
            <circle
              cx={size / 2}
              cy={size / 2}
              r={radius}
              fill="none"
              stroke="#242b29"
              strokeWidth={strokeWidth}
            />
            {arcs.map((seg) => {
              const isActive = activeKey === seg.key;
              const isDimmed = activeKey !== null && !isActive;
              return (
                <circle
                  key={seg.key}
                  cx={size / 2}
                  cy={size / 2}
                  r={radius}
                  fill="none"
                  stroke={seg.color}
                  strokeWidth={isActive ? strokeWidth + 2 : strokeWidth}
                  strokeDasharray={`${seg.arcLength} ${circumference - seg.arcLength}`}
                  strokeDashoffset={seg.dashOffset}
                  strokeLinecap="butt"
                  transform={`rotate(-90 ${size / 2} ${size / 2})`}
                  style={{
                    opacity: isDimmed ? 0.35 : 1,
                    cursor: 'pointer',
                    transition: 'opacity 0.15s ease, stroke-width 0.15s ease',
                  }}
                  onMouseEnter={() => setActiveKey(seg.key)}
                  onMouseLeave={() => setActiveKey(null)}
                />
              );
            })}
          </svg>
          <div className="emp-prof-donut-center">
            <span
              className="emp-prof-donut-val"
              style={activeSegment ? { color: activeSegment.color } : undefined}
            >
              {centerValue}
            </span>
            <span className="emp-prof-donut-cap">{centerCaption}</span>
          </div>
        </div>

        <ul className="emp-prof-legend">
          {arcs.map((seg) => {
            const isActive = activeKey === seg.key;
            return (
              <li
                key={seg.key}
                className={`emp-prof-legend-item ${isActive ? 'is-active' : ''}`}
                onMouseEnter={() => setActiveKey(seg.key)}
                onMouseLeave={() => setActiveKey(null)}
              >
                <span className="emp-prof-legend-left">
                  <span className="emp-prof-legend-dot" style={{ backgroundColor: seg.color }} />
                  <span className="emp-prof-legend-name">{seg.label}</span>
                </span>
                <span className="emp-prof-legend-val" style={{ color: seg.color }}>
                  {seg.displayValue}
                </span>
              </li>
            );
          })}
        </ul>
      </div>
    </div>
  );
}

function getInitials(name) {
  return (name || 'E')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || '')
    .join('');
}

function Icon({ name, size = 16 }) {
  const common = {
    width: size,
    height: size,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.8,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    'aria-hidden': 'true',
  };

  switch (name) {
    case 'camera':
      return (
        <svg {...common}>
          <path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z" />
          <circle cx="12" cy="13" r="3" />
        </svg>
      );
    case 'trash':
      return (
        <svg {...common}>
          <path d="M3 6h18" />
          <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6" />
          <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />
        </svg>
      );
    case 'edit':
      return (
        <svg {...common}>
          <path d="M12 20h9" />
          <path d="M16.5 3.5a2.12 2.12 0 1 1 3 3L7 19l-4 1 1-4Z" />
        </svg>
      );
    case 'mail':
      return (
        <svg {...common}>
          <rect width="20" height="16" x="2" y="4" rx="2" />
          <path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
        </svg>
      );
    case 'phone':
      return (
        <svg {...common}>
          <path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6A19.79 19.79 0 0 1 2.12 4.18 2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.12.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.58 2.81.7A2 2 0 0 1 22 16.92z" />
        </svg>
      );
    case 'building':
      return (
        <svg {...common}>
          <rect width="16" height="20" x="4" y="2" rx="2" />
          <path d="M9 22v-4h6v4" />
          <path d="M8 6h.01M16 6h.01M12 6h.01M12 10h.01M12 14h.01M16 10h.01M16 14h.01M8 10h.01M8 14h.01" />
        </svg>
      );
    case 'badge':
      return (
        <svg {...common}>
          <rect width="18" height="14" x="3" y="5" rx="2" />
          <path d="M7 15h4M15 11h2M7 11h4" />
        </svg>
      );
    case 'pin':
      return (
        <svg {...common}>
          <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z" />
          <circle cx="12" cy="10" r="3" />
        </svg>
      );
    case 'clock':
      return (
        <svg {...common}>
          <circle cx="12" cy="12" r="10" />
          <polyline points="12 6 12 12 16 14" />
        </svg>
      );
    case 'check':
      return (
        <svg {...common}>
          <path d="M20 6 9 17l-5-5" />
        </svg>
      );
    default:
      return null;
  }
}

export default function EmployeeProfile() {
  const fileInputRef = useRef(null);
  const [profile, setProfile] = useState(INITIAL_PROFILE);
  const [draft, setDraft] = useState(INITIAL_PROFILE);
  const [isEditing, setIsEditing] = useState(false);
  const [errors, setErrors] = useState({});
  const [photoError, setPhotoError] = useState('');
  const [statusMessage, setStatusMessage] = useState('');
  const [isDraggingPhoto, setIsDraggingPhoto] = useState(false);

  const activeData = isEditing ? draft : profile;

  const processAvatarFile = (file) => {
    if (!file) return;
    setPhotoError('');
    setStatusMessage('');

    if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
      setPhotoError('Please choose a JPG, PNG, or WEBP image.');
      return;
    }

    if (file.size > MAX_AVATAR_BYTES) {
      setPhotoError('Profile photo must be smaller than 2 MB.');
      return;
    }

    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === 'string' ? reader.result : '';
      setProfile((prev) => ({ ...prev, avatarUrl: dataUrl }));
      setDraft((prev) => ({ ...prev, avatarUrl: dataUrl }));
      setStatusMessage('Profile photo updated.');
    };
    reader.readAsDataURL(file);
  };

  const handleFileChange = (event) => {
    const file = event.target.files?.[0];
    processAvatarFile(file);
    event.target.value = '';
  };

  const handlePhotoDrop = (event) => {
    event.preventDefault();
    setIsDraggingPhoto(false);
    const file = event.dataTransfer.files?.[0];
    processAvatarFile(file);
  };

  const handleRemovePhoto = () => {
    setPhotoError('');
    setProfile((prev) => ({ ...prev, avatarUrl: '' }));
    setDraft((prev) => ({ ...prev, avatarUrl: '' }));
    setStatusMessage('Profile photo removed.');
  };

  const handleStartEdit = () => {
    setDraft(profile);
    setErrors({});
    setStatusMessage('');
    setIsEditing(true);
  };

  const handleCancelEdit = () => {
    setDraft(profile);
    setErrors({});
    setIsEditing(false);
  };

  const handleFieldChange = (event) => {
    const { name, value } = event.target;
    setDraft((prev) => ({ ...prev, [name]: value }));
    if (VALIDATORS[name]) {
      setErrors((prev) => ({ ...prev, [name]: VALIDATORS[name](value) }));
    }
  };

  const handleSave = (event) => {
    event.preventDefault();

    const nextErrors = {};
    for (const [field, validate] of Object.entries(VALIDATORS)) {
      const err = validate(draft[field] || '');
      if (err) nextErrors[field] = err;
    }

    setErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    const cleanedProfile = {
      ...draft,
      employeeName: draft.employeeName.trim(),
      employeeId: draft.employeeId.trim(),
      email: draft.email.trim(),
      phoneNumber: draft.phoneNumber.trim(),
      department: draft.department.trim(),
      designation: draft.designation.trim(),
      workLocation: draft.workLocation.trim(),
      shiftTiming: draft.shiftTiming.trim(),
      bio: draft.bio.trim(),
    };

    setProfile(cleanedProfile);
    setDraft(cleanedProfile);
    setIsEditing(false);
    setStatusMessage('Profile details saved successfully.');
  };

  const summaryItems = [
    { icon: 'badge', label: 'Employee ID', value: activeData.employeeId },
    { icon: 'building', label: 'Department', value: activeData.department },
    { icon: 'mail', label: 'Work Email', value: activeData.email },
    { icon: 'phone', label: 'Phone Number', value: activeData.phoneNumber ? `+91 ${activeData.phoneNumber}` : 'Not specified' },
    { icon: 'pin', label: 'Work Location', value: activeData.workLocation || 'Not specified' },
    { icon: 'clock', label: 'Shift Schedule', value: activeData.shiftTiming || 'Not specified' },
  ];

  return (
    <div className="emp-prof-page">
      <style>{`
        .emp-prof-page {
          min-height: 100vh;
          padding: 2rem 1.25rem 3rem;
          background:
            radial-gradient(circle at top right, rgba(120, 188, 180, 0.08), transparent 42%),
            #262827;
          color: #f3f6f5;
        }
        .emp-prof-shell {
          max-width: 1120px;
          margin: 0 auto;
          display: flex;
          flex-direction: column;
          gap: 1.5rem;
        }
        .emp-prof-card {
          background: #121615;
          border: 1px solid #2b3230;
          border-radius: 18px;
          box-shadow:
            0 2px 6px rgba(0, 0, 0, 0.3),
            0 16px 36px rgba(0, 0, 0, 0.36);
          overflow: hidden;
        }
        .emp-prof-cover {
          height: 148px;
          position: relative;
          background:
            radial-gradient(rgba(255, 255, 255, 0.35) 1.5px, transparent 1.5px) right 24px top 18px / 14px 14px no-repeat,
            radial-gradient(circle at 82% 24%, rgba(120, 188, 180, 0.22), transparent 44%),
            radial-gradient(circle at 18% 85%, rgba(54, 105, 114, 0.25), transparent 40%),
            linear-gradient(125deg, #0c100f 0%, #152120 55%, #1d3533 100%);
          border-bottom: 1px solid #262e2c;
        }
        .emp-prof-cover-tag {
          position: absolute;
          top: 1.15rem;
          right: 1.5rem;
          padding: 0.35rem 0.9rem;
          border-radius: 999px;
          background: #232726;
          border: 1px solid #353e3b;
          color: #78bcb4;
          font-size: 0.78rem;
          font-weight: 600;
          letter-spacing: 0.03em;
        }
        .emp-prof-hero-body {
          padding: 0 2rem 1.75rem;
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          justify-content: space-between;
          gap: 1.5rem;
          margin-top: -58px;
          position: relative;
        }
        .emp-prof-identity {
          display: flex;
          flex-wrap: wrap;
          align-items: flex-end;
          gap: 1.35rem;
        }
        .emp-prof-avatar-wrap {
          position: relative;
          width: 124px;
          height: 124px;
          flex-shrink: 0;
        }
        .emp-prof-avatar {
          width: 124px;
          height: 124px;
          border-radius: 50%;
          border: 4px solid #121615;
          box-shadow:
            0 0 0 2px rgba(120, 188, 180, 0.45),
            0 12px 28px rgba(0, 0, 0, 0.48);
          background: linear-gradient(135deg, #284644 0%, #162221 100%);
          color: #78bcb4;
          display: flex;
          align-items: center;
          justify-content: center;
          font-size: 2.25rem;
          font-weight: 700;
          letter-spacing: 0.04em;
          overflow: hidden;
        }
        .emp-prof-avatar img {
          width: 100%;
          height: 100%;
          object-fit: cover;
          display: block;
        }
        .emp-prof-camera-btn {
          position: absolute;
          right: 2px;
          bottom: 4px;
          width: 36px;
          height: 36px;
          border-radius: 50%;
          border: 2px solid #121615;
          background: #78bcb4;
          color: #0e1514;
          display: inline-flex;
          align-items: center;
          justify-content: center;
          cursor: pointer;
          box-shadow: 0 4px 12px rgba(0, 0, 0, 0.45);
          transition: transform 0.15s ease, background-color 0.15s ease;
        }
        .emp-prof-camera-btn:hover {
          background: #92cfc8;
          transform: scale(1.06);
        }
        .emp-prof-title-block {
          padding-bottom: 0.25rem;
        }
        .emp-prof-name-row {
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 0.65rem;
        }
        .emp-prof-name {
          margin: 0;
          font-size: 1.65rem;
          font-weight: 700;
          letter-spacing: -0.02em;
          color: #ffffff;
        }
        .emp-prof-status-pill {
          display: inline-flex;
          align-items: center;
          gap: 0.4rem;
          padding: 0.24rem 0.75rem;
          border-radius: 999px;
          background: rgba(120, 188, 180, 0.14);
          color: #78bcb4;
          border: 1px solid rgba(120, 188, 180, 0.35);
          font-size: 0.76rem;
          font-weight: 600;
        }
        .emp-prof-status-dot {
          width: 7px;
          height: 7px;
          border-radius: 50%;
          background: #78bcb4;
        }
        .emp-prof-meta-line {
          margin: 0.4rem 0 0;
          font-size: 0.94rem;
          color: #b4c0bc;
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          gap: 0.5rem;
        }
        .emp-prof-code-chip {
          font-size: 0.78rem;
          font-weight: 600;
          color: #78bcb4;
          background: #232726;
          border: 1px solid #353e3b;
          border-radius: 6px;
          padding: 0.14rem 0.55rem;
          font-variant-numeric: tabular-nums;
        }
        .emp-prof-hero-actions {
          display: flex;
          flex-wrap: wrap;
          gap: 0.65rem;
          align-items: center;
        }
        .emp-prof-btn {
          display: inline-flex;
          align-items: center;
          justify-content: center;
          gap: 0.45rem;
          padding: 0.62rem 1.05rem;
          border-radius: 10px;
          font-size: 0.88rem;
          font-weight: 600;
          font-family: inherit;
          cursor: pointer;
          border: 1px solid transparent;
          transition: all 0.15s ease;
        }
        .emp-prof-btn--primary {
          background: #78bcb4;
          color: #0e1514;
          box-shadow: 0 4px 14px rgba(120, 188, 180, 0.2);
        }
        .emp-prof-btn--primary:hover {
          background: #92cfc8;
        }
        .emp-prof-btn--secondary {
          background: #232726;
          color: #f1f5f4;
          border-color: #363f3c;
        }
        .emp-prof-btn--secondary:hover {
          background: #2d3331;
          border-color: #4a5753;
        }
        .emp-prof-btn--ghost-danger {
          background: rgba(239, 68, 68, 0.12);
          color: #fca5a5;
          border-color: rgba(248, 113, 113, 0.3);
        }
        .emp-prof-btn--ghost-danger:hover {
          background: rgba(239, 68, 68, 0.2);
        }
        .emp-prof-alert {
          padding: 0.85rem 1.1rem;
          border-radius: 12px;
          font-size: 0.9rem;
          font-weight: 500;
          display: flex;
          align-items: center;
          gap: 0.6rem;
        }
        .emp-prof-alert--success {
          background: rgba(120, 188, 180, 0.14);
          color: #a4dcd5;
          border: 1px solid rgba(120, 188, 180, 0.35);
        }
        .emp-prof-alert--error {
          background: rgba(239, 68, 68, 0.14);
          color: #fecaca;
          border: 1px solid rgba(248, 113, 113, 0.35);
        }
        .emp-prof-grid {
          display: grid;
          grid-template-columns: 380px 1fr;
          gap: 1.5rem;
          align-items: start;
        }
        .emp-prof-stack {
          display: flex;
          flex-direction: column;
          gap: 1.5rem;
        }
        .emp-prof-panel {
          padding: 1.5rem;
        }
        .emp-prof-panel-header {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 1rem;
          margin-bottom: 1.25rem;
          padding-bottom: 0.9rem;
          border-bottom: 1px solid #262d2b;
        }
        .emp-prof-panel-title {
          margin: 0;
          font-size: 1.06rem;
          font-weight: 700;
          color: #78bcb4;
        }
        .emp-prof-panel-sub {
          margin: 0.2rem 0 0;
          font-size: 0.82rem;
          color: #93a19d;
        }
        .emp-prof-info-list {
          display: flex;
          flex-direction: column;
          gap: 1rem;
        }
        .emp-prof-info-item {
          display: flex;
          align-items: flex-start;
          gap: 0.85rem;
        }
        .emp-prof-info-icon {
          width: 34px;
          height: 34px;
          border-radius: 50%;
          background: #78bcb4;
          color: #0e1514;
          display: grid;
          place-items: center;
          flex-shrink: 0;
        }
        .emp-prof-info-label {
          font-size: 0.74rem;
          font-weight: 600;
          text-transform: uppercase;
          letter-spacing: 0.04em;
          color: #93a19d;
        }
        .emp-prof-info-value {
          font-size: 0.92rem;
          font-weight: 600;
          color: #f3f6f5;
          word-break: break-word;
        }
        .emp-prof-donut-grid {
          display: flex;
          flex-direction: column;
          gap: 0.9rem;
          margin-bottom: 0.9rem;
        }
        .emp-prof-donut-card {
          padding: 1rem;
          border-radius: 14px;
          background: #1d2120;
          border: 1px solid #2e3533;
        }
        .emp-prof-donut-title {
          font-size: 0.8rem;
          font-weight: 600;
          color: #78bcb4;
          margin-bottom: 0.75rem;
        }
        .emp-prof-donut-row {
          display: flex;
          align-items: center;
          gap: 1rem;
        }
        .emp-prof-donut-wrap {
          position: relative;
          width: 108px;
          height: 108px;
          flex-shrink: 0;
          display: grid;
          place-items: center;
        }
        .emp-prof-donut-svg {
          display: block;
        }
        .emp-prof-donut-center {
          position: absolute;
          inset: 0;
          display: flex;
          flex-direction: column;
          align-items: center;
          justify-content: center;
          text-align: center;
          padding: 0 10px;
          pointer-events: none;
        }
        .emp-prof-donut-val {
          font-size: 0.98rem;
          font-weight: 700;
          color: #f3f6f5;
          font-variant-numeric: tabular-nums;
          line-height: 1.15;
        }
        .emp-prof-donut-cap {
          margin-top: 0.15rem;
          font-size: 0.65rem;
          color: #9aa8a4;
          font-weight: 500;
          line-height: 1.15;
        }
        .emp-prof-legend {
          list-style: none;
          margin: 0;
          padding: 0;
          flex: 1;
          min-width: 0;
          display: flex;
          flex-direction: column;
          gap: 0.45rem;
        }
        .emp-prof-legend-item {
          display: flex;
          align-items: center;
          justify-content: space-between;
          gap: 0.5rem;
          padding: 0.25rem 0.45rem;
          border-radius: 8px;
          font-size: 0.77rem;
          cursor: pointer;
          transition: background-color 0.15s ease;
        }
        .emp-prof-legend-item.is-active,
        .emp-prof-legend-item:hover {
          background: #282e2c;
        }
        .emp-prof-legend-left {
          display: inline-flex;
          align-items: center;
          gap: 0.45rem;
          min-width: 0;
        }
        .emp-prof-legend-dot {
          width: 8px;
          height: 8px;
          border-radius: 50%;
          flex-shrink: 0;
        }
        .emp-prof-legend-name {
          color: #d6dfdc;
          white-space: nowrap;
          overflow: hidden;
          text-overflow: ellipsis;
        }
        .emp-prof-legend-val {
          font-weight: 700;
          font-variant-numeric: tabular-nums;
          white-space: nowrap;
        }
        .emp-prof-kpi-grid {
          display: grid;
          grid-template-columns: repeat(3, 1fr);
          gap: 0.65rem;
        }
        .emp-prof-kpi {
          padding: 0.8rem 0.5rem;
          border-radius: 14px;
          background: #232726;
          border: 1px solid #303835;
          text-align: center;
        }
        .emp-prof-kpi--amber {
          border-color: rgba(242, 184, 102, 0.35);
          background: rgba(242, 184, 102, 0.08);
        }
        .emp-prof-kpi-val {
          font-size: 1.15rem;
          font-weight: 700;
          color: #78bcb4;
          font-variant-numeric: tabular-nums;
        }
        .emp-prof-kpi-val--amber {
          color: #f2b866;
        }
        .emp-prof-kpi-val--slate {
          color: #9db2b8;
        }
        .emp-prof-kpi-lbl {
          margin-top: 0.25rem;
          font-size: 0.76rem;
          color: #d6dfdc;
          font-weight: 500;
        }
        .emp-prof-photo-zone {
          border: 1.5px dashed #3d4b47;
          border-radius: 14px;
          padding: 1.15rem 1.25rem;
          background: #1d2120;
          display: flex;
          flex-wrap: wrap;
          align-items: center;
          justify-content: space-between;
          gap: 1rem;
          margin-bottom: 1.4rem;
          transition: border-color 0.15s ease, background-color 0.15s ease;
        }
        .emp-prof-photo-zone--dragging {
          border-color: #78bcb4;
          background: #1e2d2b;
        }
        .emp-prof-photo-preview-row {
          display: flex;
          align-items: center;
          gap: 0.95rem;
        }
        .emp-prof-mini-avatar {
          width: 52px;
          height: 52px;
          border-radius: 12px;
          background: linear-gradient(135deg, #284644, #162221);
          border: 1px solid #3d524e;
          color: #78bcb4;
          font-weight: 700;
          display: grid;
          place-items: center;
          overflow: hidden;
          flex-shrink: 0;
        }
        .emp-prof-mini-avatar img {
          width: 100%;
          height: 100%;
          object-fit: cover;
        }
        .emp-prof-photo-title {
          font-size: 0.9rem;
          font-weight: 600;
          color: #f3f6f5;
        }
        .emp-prof-photo-hint {
          font-size: 0.78rem;
          color: #93a19d;
          margin-top: 0.15rem;
        }
        .emp-prof-details-grid {
          display: grid;
          grid-template-columns: repeat(2, minmax(0, 1fr));
          gap: 1rem;
        }
        .emp-prof-detail-box {
          padding: 0.95rem 1.1rem;
          border-radius: 14px;
          background: #232726;
          border: 1px solid #303835;
        }
        .emp-prof-detail-box--full {
          grid-column: 1 / -1;
        }
        .emp-prof-field {
          display: flex;
          flex-direction: column;
          gap: 0.35rem;
        }
        .emp-prof-field--full {
          grid-column: 1 / -1;
        }
        .emp-prof-label {
          font-size: 0.82rem;
          font-weight: 600;
          color: #d6dfdc;
        }
        .emp-prof-input,
        .emp-prof-textarea {
          width: 100%;
          padding: 0.65rem 0.85rem;
          border-radius: 10px;
          border: 1px solid #353e3b;
          background: #1a1f1e;
          font-size: 0.92rem;
          font-family: inherit;
          color: #f3f6f5;
          outline: none;
          transition: border-color 0.15s ease, box-shadow 0.15s ease;
        }
        .emp-prof-input::placeholder,
        .emp-prof-textarea::placeholder {
          color: #70807b;
        }
        .emp-prof-input:focus,
        .emp-prof-textarea:focus {
          border-color: #78bcb4;
          box-shadow: 0 0 0 3px rgba(120, 188, 180, 0.2);
        }
        .emp-prof-input--error {
          border-color: #f87171;
        }
        .emp-prof-input-group {
          display: flex;
          align-items: stretch;
          width: 100%;
          border-radius: 10px;
          border: 1px solid #353e3b;
          background: #1a1f1e;
          overflow: hidden;
          transition: border-color 0.15s ease, box-shadow 0.15s ease;
        }
        .emp-prof-input-group:focus-within {
          border-color: #78bcb4;
          box-shadow: 0 0 0 3px rgba(120, 188, 180, 0.2);
        }
        .emp-prof-input-group--error {
          border-color: #f87171;
        }
        .emp-prof-prefix {
          display: inline-flex;
          align-items: center;
          padding: 0 0.8rem;
          background: #232726;
          border-right: 1px solid #353e3b;
          color: #78bcb4;
          font-size: 0.88rem;
          font-weight: 700;
          user-select: none;
        }
        .emp-prof-input-group .emp-prof-input {
          border: none;
          border-radius: 0;
          box-shadow: none;
        }
        .emp-prof-input-group .emp-prof-input:focus {
          box-shadow: none;
        }
        .emp-prof-error {
          font-size: 0.78rem;
          color: #fca5a5;
        }
        .emp-prof-form-footer {
          display: flex;
          justify-content: flex-end;
          gap: 0.75rem;
          margin-top: 1.25rem;
          padding-top: 1rem;
          border-top: 1px solid #262d2b;
        }
        @media (max-width: 920px) {
          .emp-prof-grid {
            grid-template-columns: 1fr;
          }
        }
        @media (max-width: 640px) {
          .emp-prof-hero-body {
            padding: 0 1.25rem 1.5rem;
          }
          .emp-prof-details-grid {
            grid-template-columns: 1fr;
          }
        }
        @media (max-width: 420px) {
          .emp-prof-donut-row {
            flex-direction: column;
            align-items: stretch;
          }
          .emp-prof-donut-wrap {
            margin: 0 auto;
          }
          .emp-prof-kpi-grid {
            grid-template-columns: 1fr;
          }
        }
      `}</style>

      <input
        ref={fileInputRef}
        type="file"
        accept="image/png,image/jpeg,image/webp"
        onChange={handleFileChange}
        hidden
        aria-label="Upload profile picture"
      />

      <div className="emp-prof-shell">
        <section className="emp-prof-card">
          <div className="emp-prof-cover">
            <span className="emp-prof-cover-tag">EAMS • Employee Directory</span>
          </div>

          <div className="emp-prof-hero-body">
            <div className="emp-prof-identity">
              <div className="emp-prof-avatar-wrap">
                <div className="emp-prof-avatar">
                  {activeData.avatarUrl ? (
                    <img src={activeData.avatarUrl} alt={`${activeData.employeeName} profile`} />
                  ) : (
                    <span>{getInitials(activeData.employeeName)}</span>
                  )}
                </div>
                <button
                  type="button"
                  className="emp-prof-camera-btn"
                  onClick={() => fileInputRef.current?.click()}
                  title="Upload or change profile picture"
                  aria-label="Upload or change profile picture"
                >
                  <Icon name="camera" size={16} />
                </button>
              </div>

              <div className="emp-prof-title-block">
                <div className="emp-prof-name-row">
                  <h1 className="emp-prof-name">{activeData.employeeName}</h1>
                  <span className="emp-prof-status-pill">
                    <span className="emp-prof-status-dot" />
                    Active
                  </span>
                </div>
                <p className="emp-prof-meta-line">
                  <span className="emp-prof-code-chip">{activeData.employeeId}</span>
                  <span>{activeData.designation}</span>
                  <span>•</span>
                  <span>{activeData.department}</span>
                  <span>•</span>
                  <span>Joined {activeData.joinedDate}</span>
                </p>
              </div>
            </div>

            <div className="emp-prof-hero-actions">
              <button
                type="button"
                className="emp-prof-btn emp-prof-btn--secondary"
                onClick={() => fileInputRef.current?.click()}
              >
                <Icon name="camera" size={16} />
                {activeData.avatarUrl ? 'Change Photo' : 'Add Photo'}
              </button>

              {activeData.avatarUrl && (
                <button
                  type="button"
                  className="emp-prof-btn emp-prof-btn--ghost-danger"
                  onClick={handleRemovePhoto}
                >
                  <Icon name="trash" size={15} />
                  Remove
                </button>
              )}

              {!isEditing && (
                <button
                  type="button"
                  className="emp-prof-btn emp-prof-btn--primary"
                  onClick={handleStartEdit}
                >
                  <Icon name="edit" size={15} />
                  Edit Profile
                </button>
              )}
            </div>
          </div>
        </section>

        {statusMessage && (
          <div className="emp-prof-alert emp-prof-alert--success" role="status">
            <Icon name="check" size={17} />
            <span>{statusMessage}</span>
          </div>
        )}

        {photoError && (
          <div className="emp-prof-alert emp-prof-alert--error" role="alert">
            <span>{photoError}</span>
          </div>
        )}

        <div className="emp-prof-grid">
          <div className="emp-prof-stack">
            <section className="emp-prof-card emp-prof-panel">
              <div className="emp-prof-panel-header">
                <div>
                  <h2 className="emp-prof-panel-title">Work Identity</h2>
                  <p className="emp-prof-panel-sub">Official directory &amp; shift contact</p>
                </div>
              </div>

              <div className="emp-prof-info-list">
                {summaryItems.map((item) => (
                  <div key={item.label} className="emp-prof-info-item">
                    <div className="emp-prof-info-icon">
                      <Icon name={item.icon} size={16} />
                    </div>
                    <div>
                      <div className="emp-prof-info-label">{item.label}</div>
                      <div className="emp-prof-info-value">{item.value}</div>
                    </div>
                  </div>
                ))}
              </div>
            </section>

            <section className="emp-prof-card emp-prof-panel">
              <div className="emp-prof-panel-header">
                <div>
                  <h2 className="emp-prof-panel-title">Attendance Snapshot</h2>
                  <p className="emp-prof-panel-sub">Current month summary</p>
                </div>
              </div>

              <div className="emp-prof-donut-grid">
                {ATTENDANCE_DONUTS.map((item) => (
                  <DoughnutMetric
                    key={item.title}
                    title={item.title}
                    defaultValue={item.defaultValue}
                    defaultCaption={item.defaultCaption}
                    segments={item.segments}
                  />
                ))}
              </div>

              <div className="emp-prof-kpi-grid">
                {ATTENDANCE_HIGHLIGHTS.map((item) => (
                  <div
                    key={item.label}
                    className={`emp-prof-kpi ${item.tone === 'amber' ? 'emp-prof-kpi--amber' : ''}`}
                  >
                    <div
                      className={`emp-prof-kpi-val ${item.tone === 'amber'
                        ? 'emp-prof-kpi-val--amber'
                        : item.tone === 'slate'
                          ? 'emp-prof-kpi-val--slate'
                          : ''
                        }`}
                    >
                      {item.value}
                    </div>
                    <div className="emp-prof-kpi-lbl">{item.label}</div>
                  </div>
                ))}
              </div>
            </section>
          </div>

          <section className="emp-prof-card emp-prof-panel">
            <div className="emp-prof-panel-header">
              <div>
                <h2 className="emp-prof-panel-title">
                  {isEditing ? 'Edit Profile Information' : 'Employee Details'}
                </h2>
                <p className="emp-prof-panel-sub">
                  Manage your profile picture and personal employment details
                </p>
              </div>
            </div>

            <div
              className={`emp-prof-photo-zone ${isDraggingPhoto ? 'emp-prof-photo-zone--dragging' : ''
                }`}
              onDragOver={(e) => {
                e.preventDefault();
                setIsDraggingPhoto(true);
              }}
              onDragLeave={() => setIsDraggingPhoto(false)}
              onDrop={handlePhotoDrop}
            >
              <div className="emp-prof-photo-preview-row">
                <div className="emp-prof-mini-avatar">
                  {activeData.avatarUrl ? (
                    <img src={activeData.avatarUrl} alt="Avatar preview" />
                  ) : (
                    <span>{getInitials(activeData.employeeName)}</span>
                  )}
                </div>
                <div>
                  <div className="emp-prof-photo-title">Profile Picture</div>
                  <div className="emp-prof-photo-hint">
                    Drag &amp; drop an image here, or click Upload (JPG, PNG, WEBP up to 2 MB)
                  </div>
                </div>
              </div>

              <div className="emp-prof-hero-actions">
                <button
                  type="button"
                  className="emp-prof-btn emp-prof-btn--secondary"
                  onClick={() => fileInputRef.current?.click()}
                >
                  <Icon name="camera" size={15} />
                  Upload Photo
                </button>
              </div>
            </div>

            {isEditing ? (
              <form onSubmit={handleSave} noValidate>
                <div className="emp-prof-details-grid">
                  {EDIT_FIELDS.map((field) => {
                    const error = errors[field.name];
                    const inputElement = (
                      <input
                        id={`prof-${field.name}`}
                        name={field.name}
                        type={field.type}
                        value={draft[field.name]}
                        onChange={handleFieldChange}
                        inputMode={field.inputMode}
                        maxLength={field.maxLength}
                        className={`emp-prof-input ${!field.prefix && error ? 'emp-prof-input--error' : ''
                          }`}
                      />
                    );
                    return (
                      <div key={field.name} className="emp-prof-field">
                        <label htmlFor={`prof-${field.name}`} className="emp-prof-label">
                          {field.label}
                          {field.required && <span style={{ color: '#f87171' }}> *</span>}
                        </label>
                        {field.prefix ? (
                          <div
                            className={`emp-prof-input-group ${error ? 'emp-prof-input-group--error' : ''
                              }`}
                          >
                            <span className="emp-prof-prefix">{field.prefix}</span>
                            {inputElement}
                          </div>
                        ) : (
                          inputElement
                        )}
                        {error && <span className="emp-prof-error">{error}</span>}
                      </div>
                    );
                  })}

                  <div className="emp-prof-field emp-prof-field--full">
                    <label htmlFor="prof-bio" className="emp-prof-label">
                      Professional Summary
                    </label>
                    <textarea
                      id="prof-bio"
                      name="bio"
                      rows={3}
                      value={draft.bio}
                      onChange={handleFieldChange}
                      maxLength={300}
                      className="emp-prof-textarea"
                      placeholder="Brief summary of your role and team responsibilities..."
                    />
                  </div>
                </div>

                <div className="emp-prof-form-footer">
                  <button
                    type="button"
                    className="emp-prof-btn emp-prof-btn--secondary"
                    onClick={handleCancelEdit}
                  >
                    Cancel
                  </button>
                  <button type="submit" className="emp-prof-btn emp-prof-btn--primary">
                    <Icon name="check" size={16} />
                    Save Changes
                  </button>
                </div>
              </form>
            ) : (
              <div className="emp-prof-details-grid">
                {EDIT_FIELDS.map((field) => (
                  <div key={field.name} className="emp-prof-detail-box">
                    <div className="emp-prof-info-label">{field.label}</div>
                    <div className="emp-prof-info-value" style={{ marginTop: '0.28rem' }}>
                      {field.name === 'phoneNumber' && profile[field.name]
                        ? `+91 ${profile[field.name]}`
                        : profile[field.name] || '—'}
                    </div>
                  </div>
                ))}
                <div className="emp-prof-detail-box emp-prof-detail-box--full">
                  <div className="emp-prof-info-label">Professional Summary</div>
                  <div
                    className="emp-prof-info-value"
                    style={{ marginTop: '0.32rem', fontWeight: 500, color: '#d1dbd8' }}
                  >
                    {profile.bio || 'No summary provided yet.'}
                  </div>
                </div>
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
