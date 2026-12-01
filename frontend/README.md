
# Frontend - React Application

## Overview

This is the frontend application developed using React.js.
It provides the user interface and communicates with the
Java backend through REST APIs.

## Tech Stack

- React.js
- JavaScript
- HTML5
- CSS3
- Bootstrap / Material UI (if applicable)
- Axios / Fetch API
- React Router (if applicable)

## Prerequisites

- Node.js
- npm
- Visual Studio Code (recommended)

## Installation

1. Navigate to the frontend directory:

   ```bash
   cd frontend
   ```

2. Install dependencies:

   ```bash
   npm install
   ```

3. Configure environment variables if required.

   Create a `.env` file:

   ```env
   REACT_APP_API_URL=http://localhost:8080
   ```

   Note: For Vite projects, use `VITE_API_URL` instead.

## Run the Application

For Create React App:

```bash
npm start
```

For Vite:

```bash
npm run dev
```

The application will generally run at:

http://localhost:3000 (Create React App)

or

http://localhost:5173 (Vite)

## Build for Production

```bash
npm run build
```

## Backend Integration

The frontend communicates with the Java backend using REST APIs.

Make sure the backend server is running before accessing
backend-dependent features.

## Development Guidelines

- Create reusable components.
- Maintain a clean folder structure.
- Keep API calls inside service files.
- Store sensitive configuration in environment variables.
- Follow consistent naming conventions.

