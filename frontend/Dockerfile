# Frontend imaji -- iki asamali.
#
# NEDEN IKI ASAMA: React kodu tarayicida calisir, sunucuda Node'a ihtiyac
# yoktur. Derleme bittiginde elde yalnizca statik dosyalar (html/js/css)
# kalir. Bu yuzden calisma asamasinda Node degil kucuk bir nginx kullaniyoruz:
# ~1 GB'lik Node imaji yerine ~50 MB.

# --- 1. asama: derleme ----------------------------------------------------
FROM node:24-alpine AS derleme

WORKDIR /derleme

# Once YALNIZCA bagimlilik listesi kopyalaniyor. Kaynak kod degistiginde
# Docker bu katmani onbellekten alir; yani "npm ci" her kod degisikliginde
# degil, sadece bagimlilik listesi degistiginde bastan calisir.
COPY package.json package-lock.json ./

# npm ci (npm install degil): package-lock.json'a birebir uyar ve surumleri
# kendiliginden yukseltmez. Derlemenin bugun de alti ay sonra da ayni
# sonucu vermesi icin.
RUN npm ci

COPY . .
RUN npm run build

# --- 2. asama: sunma ------------------------------------------------------
FROM nginx:alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=derleme /derleme/dist /usr/share/nginx/html

EXPOSE 80
