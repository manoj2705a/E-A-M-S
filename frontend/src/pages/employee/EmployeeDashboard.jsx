import React, { useState, useEffect } from "react";
import {
  House,
  Bell,
  ChevronDown,
  Camera,
  CalendarDays,
  Mail,
  Phone,
  Building2,
  Clock3,
  LogIn,
  LogOut,
  Coffee,
  CheckCircle2,
  UserX,
} from "lucide-react";
import "./EmployeeDashboard.css";

function EmployeeDashboard() {
  const [profileImage, setProfileImage] = useState(null);

  const [currentTime, setCurrentTime] = useState(new Date());

  const [checkInTime, setCheckInTime] = useState(null);
  const [lunchOutTime, setLunchOutTime] = useState(null);
  const [lunchInTime, setLunchInTime] = useState(null);
  const [checkOutTime, setCheckOutTime] = useState(null);

  useEffect(() => {
    const timer = setInterval(() => {
      setCurrentTime(new Date());
    }, 1000);

    return () => clearInterval(timer);
  }, []);

  const employeeName = "Jeeva";

  const initials = employeeName
    .split(" ")
    .map((name) => name[0])
    .join("")
    .toUpperCase();

  const handleImageUpload = (event) => {
    const file = event.target.files[0];

    if (file) {
      setProfileImage(URL.createObjectURL(file));
    }
  };

  const formatTime = (time) => {
    if (!time) return "--:--";

    return time.toLocaleTimeString("en-IN", {
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
      hour12: true,
    });
  };

  const currentDate = currentTime.toLocaleDateString("en-IN", {
    weekday: "long",
    day: "2-digit",
    month: "long",
    year: "numeric",
  });

  const handleCheckIn = () => {
    if (!checkInTime) {
      setCheckInTime(new Date());
    }
  };

  const handleLunchOut = () => {
    if (checkInTime && !lunchOutTime && !checkOutTime) {
      setLunchOutTime(new Date());
    }
  };

  const handleLunchIn = () => {
    if (lunchOutTime && !lunchInTime && !checkOutTime) {
      setLunchInTime(new Date());
    }
  };

  const handleCheckOut = () => {
    if (checkInTime && !checkOutTime && (!lunchOutTime || lunchInTime)) {
      setCheckOutTime(new Date());
    }
  };

  const attendanceStatus = checkOutTime
    ? "Day Completed"
    : lunchOutTime && !lunchInTime
      ? "On Lunch Break"
      : checkInTime
        ? "Working"
        : "Not Checked In";

  return (
    <div className="employee-dashboard">
      <nav className="dashboard-navbar">
        <div className="navbar-left">
          <House className="home-icon" size={38} />

          <div className="navbar-title">
            <h2>My Dashboard</h2>
            <p>Welcome back, Jeeva! 👋</p>
          </div>
        </div>

        <div className="navbar-right">
          <div className="notification-icon">
            <Bell size={30} />
            <span className="notification-count">2</span>
          </div>

          <div className="navbar-profile">
            <div className="profile-initials">{initials}</div>
            <span>{employeeName}</span>
          </div>

          <button className="navbar-logout" onClick={() => {}}>
            <LogOut size={17} />
            <span>Logout</span>
          </button>
        </div>
      </nav>

      <section className="attendance-banner">
        <div className="banner-content">
          <h1>Track Your Attendance</h1>
          <p>
            Manage your daily attendance and keep track of your working hours
            effortlessly.
          </p>
        </div>

        <div className="banner-icon">
          <div className="banner-calendar">
            <span>📅</span>
          </div>
        </div>
      </section>

      <div className="dashboard-content-row">
        <section className="employee-profile-card">
          <div className="profile-top">
            <div className="profile-photo-container">
              <div className="profile-photo">
                {profileImage ? (
                  <img src={profileImage} alt="Employee Profile" />
                ) : (
                  <span>{initials}</span>
                )}
              </div>

              <label
                htmlFor="profile-upload"
                className="profile-camera"
                title="Upload Profile Picture"
              >
                <Camera size={21} />
              </label>

              <input
                type="file"
                id="profile-upload"
                accept="image/*"
                onChange={handleImageUpload}
                hidden
              />
            </div>

            <div className="profile-details">
              <h2>{employeeName}</h2>
              <p>Software Developer</p>
            </div>
          </div>

          <div className="profile-information">
            <div className="profile-info-row">
              <CalendarDays size={25} />
              <span>EMP001</span>
            </div>

            <div className="profile-info-row">
              <Mail size={25} />
              <span>jeee@company.com</span>
            </div>

            <div className="profile-info-row">
              <Phone size={25} />
              <span>+91 98765 43210</span>
            </div>

            <div className="profile-info-row">
              <Building2 size={25} />
              <span>IT Department</span>
            </div>
          </div>
        </section>

        <section className="live-clock-card">
          <div className="live-clock-heading">
            <div className="live-clock-icon">
              <Clock3 size={22} />
            </div>

            <div>
              <h2>Live Attendance</h2>
              <p>Track your working hours</p>
            </div>

            <span className="live-indicator">LIVE</span>
          </div>

          <div className="live-clock-display">
            <h1>{formatTime(currentTime)}</h1>
            <p>{currentDate}</p>
          </div>

          <div className="attendance-status">
            <span className="status-label">Attendance Status</span>

            <span
              className={`status-value ${
                checkOutTime
                  ? "status-completed"
                  : lunchOutTime && !lunchInTime
                    ? "status-pending"
                    : checkInTime
                      ? "status-working"
                      : "status-pending"
              }`}
            >
              {attendanceStatus}
            </span>
          </div>

          <div className="attendance-action-buttons">
            <button
              className="check-in-button"
              onClick={handleCheckIn}
              disabled={!!checkInTime}
            >
              <LogIn size={17} />
              {checkInTime ? "Checked In" : "Check In"}
            </button>

            <button
              className="lunch-out-button"
              onClick={handleLunchOut}
              disabled={!checkInTime || !!lunchOutTime || !!checkOutTime}
            >
              <Coffee size={17} />
              {lunchOutTime ? "Lunch Out Done" : "Lunch Out"}
            </button>

            <button
              className="lunch-in-button"
              onClick={handleLunchIn}
              disabled={!lunchOutTime || !!lunchInTime || !!checkOutTime}
            >
              <Coffee size={17} />
              {lunchInTime ? "Lunch In Done" : "Lunch In"}
            </button>

            <button
              className="check-out-button"
              onClick={handleCheckOut}
              disabled={
                !checkInTime ||
                !!checkOutTime ||
                (!!lunchOutTime && !lunchInTime)
              }
            >
              <LogOut size={17} />
              {checkOutTime ? "Checked Out" : "Check Out"}
            </button>
          </div>

          <div className="attendance-time-details">
            <div>
              <span>Check In:</span>
              <strong>{formatTime(checkInTime)}</strong>
            </div>

            <div>
              <span>Lunch Out:</span>
              <strong>{formatTime(lunchOutTime)}</strong>
            </div>

            <div>
              <span>Lunch In:</span>
              <strong>{formatTime(lunchInTime)}</strong>
            </div>

            <div>
              <span>Check Out:</span>
              <strong>{formatTime(checkOutTime)}</strong>
            </div>
          </div>
        </section>
      </div>

      <section className="attendance-summary">
        <div className="summary-heading">
          <div>
            <h2>Attendance Summary</h2>
            <p>Your monthly attendance overview</p>
          </div>

          <span className="summary-month">December 2026</span>
        </div>

        <div className="summary-cards">
          <div className="summary-card working-days">
            <div className="summary-icon">
              <CalendarDays size={24} />
            </div>
            <div>
              <h3>22</h3>
              <p>Total Working Days</p>
            </div>
          </div>

          <div className="summary-card present-days">
            <div className="summary-icon">
              <CheckCircle2 size={24} />
            </div>
            <div>
              <h3>19</h3>
              <p>Present Days</p>
            </div>
          </div>

          <div className="summary-card absent-days">
            <div className="summary-icon">
              <UserX size={24} />
            </div>
            <div>
              <h3>3</h3>
              <p>Absent Days</p>
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}

export default EmployeeDashboard;
