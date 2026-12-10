package com.bookflow.automation.whatsapp;

/** Un cliente pidió por el bot hablar con una persona del negocio. */
public record HumanHandoffRequested(Long companyId, String phone, String name) {
}
