package com.uab.backend.entity;

/**
 * Hesabin hangi yoldan giris yapabilecegi.
 *
 * Neden ayri bir alan: "sifresi yok" bilgisini password_hash'in bos
 * olmasindan CIKARMAK istemiyoruz. Boyle bir cikarim, ileride bir kod
 * yolunun "hash yoksa dogrulamayi atla" diye yorumlamasi riskini tasir --
 * yani tam tersi sonucu dogurur. Niyet acikca yazili olsun.
 */
public enum LoginMethod {

    /** Sifreyle giris yapar. Yoneticiler bu yolda kalir. */
    PASSWORD,

    /**
     * Yalnizca e-devlet ile girer; sifre dogrulamasi her halukarda reddedilir.
     * Adaylar teslimde bu yola gecer.
     */
    EDEVLET
}
