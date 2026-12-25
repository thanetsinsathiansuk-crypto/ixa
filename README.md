# IXA Quinque Lance (Minecraft 1.20.1 Forge)

## สร้างไฟล์ .jar
**วิธี A (คอมพิวเตอร์, ต้องมี JDK 17)**
1. โหลด Forge MDK 1.20.1 จาก files.minecraftforge.net แล้วแตกไฟล์
2. ลบโฟลเดอร์ `src` ของ MDK แล้วใส่ `src` จากโปรเจกต์นี้แทน
3. รัน `gradlew build` (Mac/Linux: `./gradlew build`)
4. ไฟล์อยู่ใน `build/libs/` (ชื่ออาจเป็น examplemod-*.jar ใช้ได้ปกติ)

**วิธี B (GitHub Actions)**
อัปโหลดไฟล์ทั้งหมด รวมโฟลเดอร์ `.github` ขึ้น repository ใหม่ แล้วดูแท็บ Actions
โหลด artifact `ixalance-jar`

## ในเกม
- หยิบหอกจากแท็บ Combat ในโหมด Creative
- คลิกซ้าย: แทงหนามจากมิติ / กด V ค้างเพื่อเล็ง ปล่อยเพื่อปา / C: 20 ประตูมิติ (ถือหอกในมือหลัก)
- ปรับ Simulation/Render Distance อย่างน้อย 12 chunks

**สำรองโลกก่อนใช้** บล็อกและของในกล่องที่โดนจะหายถาวร
