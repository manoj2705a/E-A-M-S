import axios from "axios";

const api = axios.create({
  baseURL: (import.meta.env.VITE_API_URL || "http://localhost:8080").replace(/\/$/, ""),
  timeout: 20000,
});

// Do not set Content-Type globally. Axios must set the multipart boundary
// automatically when attendance requests send FormData.
api.interceptors.request.use((config) => {
  const token = localStorage.getItem("eams_access_token");
  config.headers = config.headers || {};

  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }

  if (config.data instanceof FormData) {
    if (typeof config.headers.delete === "function") {
      config.headers.delete("Content-Type");
    } else {
      delete config.headers["Content-Type"];
    }
  } else if (!config.headers["Content-Type"]) {
    config.headers["Content-Type"] = "application/json";
  }

  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 && localStorage.getItem("eams_access_token")) {
      localStorage.removeItem("eams_access_token");
      localStorage.removeItem("eams_user");
      localStorage.removeItem("eams_role");
      window.dispatchEvent(new Event("eams:unauthorized"));
    }
    return Promise.reject(error);
  }
);

export default api;
