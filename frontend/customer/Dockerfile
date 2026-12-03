# Customer app: React (Create React App) dev server on port 3000.
FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --no-audit --no-fund
COPY . .
EXPOSE 3000
# Lint warnings stay warnings in the dev server (CI checks them separately).
ENV CI=false
CMD ["npm", "start"]
