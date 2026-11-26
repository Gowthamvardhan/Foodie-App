import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { resolve } from 'path';

/**
 * Serves Foodie on ONE single port (5173):
 * - /               -> redirects directly to /customer/ (public Foodie Customer Portal)
 * - /login          -> Unified Foodie Login Page (?role=customer|seller|rider)
 * - /customer/*     -> Customer Portal
 * - /seller/*       -> Seller Panel
 * - /rider/*        -> Rider Portal
 */
function foodieMultiPortalFallback() {
  return {
    name: 'foodie-multi-portal-fallback',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const rawUrl = req.url || '/';
        const [pathname, query] = rawUrl.split('?');

        // Skip API, Vite internals, and static files with extensions
        if (
          pathname.startsWith('/api') ||
          pathname.startsWith('/uploads') ||
          pathname.startsWith('/@') ||
          pathname.startsWith('/node_modules') ||
          pathname.startsWith('/src/') ||
          pathname.startsWith('/customer/src/') ||
          pathname.startsWith('/seller/src/') ||
          pathname.startsWith('/rider/src/') ||
          /\.[a-zA-Z0-9]+$/.test(pathname)
        ) {
          return next();
        }

        // Opening root / goes directly to Customer Portal (unless ?role= was passed for legacy login links)
        if (pathname === '/') {
          if (query && query.includes('role=')) {
            res.statusCode = 302;
            res.setHeader('Location', '/login?' + query);
            res.end();
            return;
          }
          res.statusCode = 302;
          res.setHeader('Location', '/customer/');
          res.end();
          return;
        }

        if (pathname === '/login' || pathname.startsWith('/login/')) {
          req.url = '/index.html';
        } else if (pathname === '/customer' || pathname.startsWith('/customer/')) {
          req.url = '/customer/index.html';
        } else if (pathname === '/seller' || pathname.startsWith('/seller/')) {
          req.url = '/seller/index.html';
        } else if (pathname === '/rider' || pathname.startsWith('/rider/')) {
          req.url = '/rider/index.html';
        }
        next();
      });
    },
  };
}

export default defineConfig({
  plugins: [react(), foodieMultiPortalFallback()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api/rider': {
        target: 'http://localhost:8083',
        changeOrigin: true,
      },
      '/api/order-source': {
        target: 'http://localhost:8083',
        changeOrigin: true,
      },
      '/api/tracking': {
        target: 'http://localhost:8083',
        changeOrigin: true,
      },
      '/api/seller-gateway': {
        target: 'http://localhost:8082',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/seller-gateway/, ''),
      },
      '/uploads': {
        target: 'http://localhost:8082',
        changeOrigin: true,
      },
      '/api': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
    },
  },
  build: {
    rollupOptions: {
      input: {
        main: resolve(__dirname, 'index.html'),
        customer: resolve(__dirname, 'customer/index.html'),
        seller: resolve(__dirname, 'seller/index.html'),
        rider: resolve(__dirname, 'rider/index.html'),
      },
    },
  },
});
