import React from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import "leaflet/dist/leaflet.css";
import App from "./App";
import { CounterProvider } from "./counter/CounterProvider";
import { FleetProvider } from "./fleet";
import { SessionProvider } from "./session";
import "./styles.css";

createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <BrowserRouter>
      <SessionProvider>
        <FleetProvider>
          <CounterProvider>
            <App />
          </CounterProvider>
        </FleetProvider>
      </SessionProvider>
    </BrowserRouter>
  </React.StrictMode>
);
