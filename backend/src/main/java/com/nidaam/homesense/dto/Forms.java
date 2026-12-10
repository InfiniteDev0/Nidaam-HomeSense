package com.nidaam.homesense.dto;

import com.nidaam.homesense.model.entity.Enums;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Validated HTML form backing objects. */
public final class Forms {

    private Forms() {
    }

    public static class Registration {
        @NotBlank(message = "Enter your full name")
        @Size(max = 120)
        private String fullName;
        @NotBlank(message = "Enter your email address")
        @Email(message = "Enter a valid email address")
        @Size(max = 190)
        private String email;
        @NotBlank(message = "Choose a password")
        @Size(min = 8, max = 72, message = "Use 8 to 72 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Include at least one letter and one number")
        private String password;
        @NotBlank(message = "Repeat your password")
        private String confirmPassword;
        private String gender;
        @Past(message = "Date of birth must be in the past")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate dateOfBirth;
        private String maritalStatus;
        @Size(max = 80)
        private String city;
        private List<String> preferredCategories = new ArrayList<>();

        public String getFullName() { return fullName; }
        public void setFullName(String v) { this.fullName = v; }
        public String getEmail() { return email; }
        public void setEmail(String v) { this.email = v; }
        public String getPassword() { return password; }
        public void setPassword(String v) { this.password = v; }
        public String getConfirmPassword() { return confirmPassword; }
        public void setConfirmPassword(String v) { this.confirmPassword = v; }
        public String getGender() { return gender; }
        public void setGender(String v) { this.gender = v; }
        public LocalDate getDateOfBirth() { return dateOfBirth; }
        public void setDateOfBirth(LocalDate v) { this.dateOfBirth = v; }
        public String getMaritalStatus() { return maritalStatus; }
        public void setMaritalStatus(String v) { this.maritalStatus = v; }
        public String getCity() { return city; }
        public void setCity(String v) { this.city = v; }
        public List<String> getPreferredCategories() { return preferredCategories; }
        public void setPreferredCategories(List<String> v) { this.preferredCategories = v; }
    }

    public static class Profile {
        @NotBlank(message = "Enter your full name")
        @Size(max = 120)
        private String fullName;
        private String gender;
        @Past(message = "Date of birth must be in the past")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        private LocalDate dateOfBirth;
        private String maritalStatus;
        @Size(max = 30)
        private String phone;
        @Size(max = 200)
        private String addressLine;
        @Size(max = 80)
        private String city;
        private List<String> preferredCategories = new ArrayList<>();

        public String getFullName() { return fullName; }
        public void setFullName(String v) { this.fullName = v; }
        public String getGender() { return gender; }
        public void setGender(String v) { this.gender = v; }
        public LocalDate getDateOfBirth() { return dateOfBirth; }
        public void setDateOfBirth(LocalDate v) { this.dateOfBirth = v; }
        public String getMaritalStatus() { return maritalStatus; }
        public void setMaritalStatus(String v) { this.maritalStatus = v; }
        public String getPhone() { return phone; }
        public void setPhone(String v) { this.phone = v; }
        public String getAddressLine() { return addressLine; }
        public void setAddressLine(String v) { this.addressLine = v; }
        public String getCity() { return city; }
        public void setCity(String v) { this.city = v; }
        public List<String> getPreferredCategories() { return preferredCategories; }
        public void setPreferredCategories(List<String> v) { this.preferredCategories = v; }
    }

    public static class Checkout {
        @NotBlank(message = "Enter the recipient's name")
        @Size(max = 120)
        private String shipFullName;
        @NotBlank(message = "Enter a phone number for delivery")
        @Size(max = 30)
        private String shipPhone;
        @NotBlank(message = "Enter a delivery address")
        @Size(max = 200)
        private String shipAddress;
        @NotBlank(message = "Enter a city")
        @Size(max = 80)
        private String shipCity;
        @NotNull(message = "Choose a payment method")
        private Enums.PaymentMethod paymentMethod = Enums.PaymentMethod.CASH_ON_DELIVERY;
        private String offerCode;

        public String getShipFullName() { return shipFullName; }
        public void setShipFullName(String v) { this.shipFullName = v; }
        public String getShipPhone() { return shipPhone; }
        public void setShipPhone(String v) { this.shipPhone = v; }
        public String getShipAddress() { return shipAddress; }
        public void setShipAddress(String v) { this.shipAddress = v; }
        public String getShipCity() { return shipCity; }
        public void setShipCity(String v) { this.shipCity = v; }
        public Enums.PaymentMethod getPaymentMethod() { return paymentMethod; }
        public void setPaymentMethod(Enums.PaymentMethod v) { this.paymentMethod = v; }
        public String getOfferCode() { return offerCode; }
        public void setOfferCode(String v) { this.offerCode = v; }
    }

    public static class ReviewForm {
        @NotNull(message = "Choose a rating")
        @Min(1)
        @Max(5)
        private Integer rating;
        @NotBlank(message = "Add a short title")
        @Size(max = 120)
        private String title;
        @NotBlank(message = "Tell other shoppers what you think")
        @Size(max = 2000)
        private String body;

        public Integer getRating() { return rating; }
        public void setRating(Integer v) { this.rating = v; }
        public String getTitle() { return title; }
        public void setTitle(String v) { this.title = v; }
        public String getBody() { return body; }
        public void setBody(String v) { this.body = v; }
    }

    public static class ProductForm {
        @NotBlank(message = "Enter a product name")
        @Size(min = 2, max = 160)
        private String name;
        @NotBlank(message = "Choose a product type")
        private String typeCode;
        @Size(max = 40)
        private String style;
        @Size(max = 80)
        private String material;
        @Size(max = 40)
        private String colorName;
        @NotBlank
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Choose a main colour")
        private String artMain = "#C8A06E";
        @NotBlank
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Choose an accent colour")
        private String artAccent = "#8F6B42";
        @Size(max = 2000)
        private String description;
        @Size(max = 300)
        private String tags;
        @NotNull(message = "Enter a price")
        @DecimalMin(value = "0.01", message = "Price must be greater than zero")
        private Double price;
        @NotNull(message = "Enter a stock quantity")
        @Min(value = 0, message = "Stock cannot be negative")
        private Integer stock;
        @NotNull(message = "Enter a low-stock level")
        @Min(0)
        private Integer lowStockThreshold = 5;
        @Size(max = 2000)
        private String specs;
        private boolean active = true;

        public String getName() { return name; }
        public void setName(String v) { this.name = v; }
        public String getTypeCode() { return typeCode; }
        public void setTypeCode(String v) { this.typeCode = v; }
        public String getStyle() { return style; }
        public void setStyle(String v) { this.style = v; }
        public String getMaterial() { return material; }
        public void setMaterial(String v) { this.material = v; }
        public String getColorName() { return colorName; }
        public void setColorName(String v) { this.colorName = v; }
        public String getArtMain() { return artMain; }
        public void setArtMain(String v) { this.artMain = v; }
        public String getArtAccent() { return artAccent; }
        public void setArtAccent(String v) { this.artAccent = v; }
        public String getDescription() { return description; }
        public void setDescription(String v) { this.description = v; }
        public String getTags() { return tags; }
        public void setTags(String v) { this.tags = v; }
        public Double getPrice() { return price; }
        public void setPrice(Double v) { this.price = v; }
        public Integer getStock() { return stock; }
        public void setStock(Integer v) { this.stock = v; }
        public Integer getLowStockThreshold() { return lowStockThreshold; }
        public void setLowStockThreshold(Integer v) { this.lowStockThreshold = v; }
        public String getSpecs() { return specs; }
        public void setSpecs(String v) { this.specs = v; }
        public boolean isActive() { return active; }
        public void setActive(boolean v) { this.active = v; }
    }

    public static class Campaign {
        @NotBlank(message = "Name this campaign")
        @Size(max = 120)
        private String name;
        @NotNull(message = "Enter a discount")
        @Min(value = 1, message = "Discount must be at least 1%")
        @Max(value = 60, message = "Discount cannot exceed 60%")
        private Integer discountPercent = 10;
        @NotBlank(message = "Write the alert customers will see")
        @Size(max = 400)
        private String message = "We have missed you. Here is a little something for your next piece.";
        @NotNull(message = "Enter how long the offer lasts")
        @Min(value = 1, message = "Offer must last at least 1 day")
        @Max(value = 90, message = "Offer cannot last more than 90 days")
        private Integer validDays = 14;

        public String getName() { return name; }
        public void setName(String v) { this.name = v; }
        public Integer getDiscountPercent() { return discountPercent; }
        public void setDiscountPercent(Integer v) { this.discountPercent = v; }
        public String getMessage() { return message; }
        public void setMessage(String v) { this.message = v; }
        public Integer getValidDays() { return validDays; }
        public void setValidDays(Integer v) { this.validDays = v; }
    }

    public static class AutomationSettings {
        private boolean enabled;
        @NotNull
        @Min(0)
        @Max(60)
        private Integer highDiscount;
        @NotNull
        @Min(0)
        @Max(60)
        private Integer mediumDiscount;
        @NotNull
        @Min(1)
        @Max(90)
        private Integer validDays;
        @NotNull
        @Min(1)
        @Max(365)
        private Integer cooldownDays;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean v) { this.enabled = v; }
        public Integer getHighDiscount() { return highDiscount; }
        public void setHighDiscount(Integer v) { this.highDiscount = v; }
        public Integer getMediumDiscount() { return mediumDiscount; }
        public void setMediumDiscount(Integer v) { this.mediumDiscount = v; }
        public Integer getValidDays() { return validDays; }
        public void setValidDays(Integer v) { this.validDays = v; }
        public Integer getCooldownDays() { return cooldownDays; }
        public void setCooldownDays(Integer v) { this.cooldownDays = v; }
    }
}
