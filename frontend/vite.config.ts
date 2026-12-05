import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// The console is served from the backend at /console in production and from Vite at / in
// development; BASE_PATH overrides the asset prefix for a subpath deployment.
export default defineConfig({
  plugins: [react()],
  base: process.env.BASE_PATH ?? "/",
  server: {
    port: 5190,
    proxy: {
      "/api": {
        target: process.env.REGISTRY_API ?? "http://127.0.0.1:18120",
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: "dist",
    sourcemap: false,
  },
});
