
import api from './api';

export async function registerEmployee(employeeData) {
  const { data } = await api.post('/api/auth/register', employeeData);

  if (!data?.success) {
    throw new Error(data?.message || 'Employee registration failed.');
  }

  return data;
}

export async function loginEmployee(email, password) {
  const { data } = await api.post('/api/auth/login', {
    email,
    password,
  });

  if (!data?.success || !data?.accessToken) {
    throw new Error(data?.message || 'Login failed. Check your credentials.');
  }

  localStorage.setItem('eams_access_token', data.accessToken);
  localStorage.setItem('eams_user', JSON.stringify(data.employee || {}));
  localStorage.setItem('eams_role', 'EMPLOYEE');
  localStorage.removeItem('eams_employee_attendance_today');
  window.dispatchEvent(new Event('eams:attendance-updated'));

  return data;
}

export async function loginHR(email, password) {
  throw new Error(
    'HR login API and HR role authorization are not available in the current backend yet. Ask your backend team to provide an HR login endpoint.'
  );
}

export function logout() {
  localStorage.removeItem('eams_access_token');
  localStorage.removeItem('eams_user');
  localStorage.removeItem('eams_role');
  localStorage.removeItem('eams_employee_attendance_today');
  window.dispatchEvent(new Event('eams:attendance-updated'));
}
